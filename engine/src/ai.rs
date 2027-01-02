// SPDX-License-Identifier: EUPL-1.2

//! The computer players. Strength is one choice for the whole table:
//!
//! | Table | Before card play | Card play |
//! |---|---|---|
//! | Rookie | rules of thumb with mistakes | rules of thumb with mistakes |
//! | Easy | hand evaluation | rules of thumb |
//! | Medium | hand evaluation | neural model, sampled |
//! | Strong | hand evaluation, more samples | neural model, best card |
//! | Mephisto, God Mode | sure games only | double-dummy |
//!
//! Bidding by hand evaluation and the search for sure games take many seconds
//! of CPU time on an old tablet, so [`Players::prepare`] does them for the
//! next deal while the current one is played. Nothing leaks: the prepared
//! decisions are exactly those the seat would take later from its own view.

use std::collections::{HashMap, HashSet};
use std::num::NonZeroUsize;
use std::sync::{Arc, Mutex, MutexGuard, TryLockError};
use std::time::{Duration, Instant};

use serde::{Deserialize, Serialize};
use skat_ai::{NeuralOpponent, Opponent, Player, Profile};
use skat_analysis::bid_value::sure_value;
use skat_analysis::sampling::World;
use skat_analysis::{Budget, Cancel, with_max_threads};
use skat_core::{
    Action, Announcement, CardSet, Contract, Deal, Game, Phase, PlayerView, RuleConfig, Seat,
    spitzen,
};
use skat_nn::{Choice, ModelError, NeuralModel, PolicyLevel};

use crate::concede::{self, Answer, Stage};
use crate::mephisto::{self, SureGame, SureGames, Table};
use crate::scoring::{player_of, seat_of};
use crate::session::{HUMAN, Level, Mode, Session, deal_seed, dealer_of, mix};

/// Nodes per sampled deal in the hand evaluation. Grand-Coach allows 10⁸,
/// which costs minutes on a Cortex-A53; the rare harder samples are dropped.
const PLAN_NODES: u64 = 3_000_000;
/// Longest wait for an unprepared decision before card play. What is missing
/// by then is decided by the rules of thumb.
const PATIENCE: Duration = Duration::from_secs(4);
/// The same for the sure games of an all-seeing player.
const SURE_PATIENCE: Duration = Duration::from_secs(6);
/// Longest wait for a double-dummy card.
const CARD_PATIENCE: Duration = Duration::from_secs(6);

/// A declarer's prepared discard and announcement.
#[derive(Clone, Copy, Debug)]
struct Plan {
    discard: Option<CardSet>,
    announcement: Announcement,
    /// Highest bid the announcement covers.
    covers: u16,
}

/// What [`Players::prepare`] works out: the auction of one deal.
#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct Work {
    mode: Mode,
    level: Level,
    kontra: bool,
    seed: u64,
    number: u32,
}

impl Work {
    /// The auction `ahead` games after the current one of `session`.
    pub fn of(session: &Session, ahead: u32) -> Work {
        let config = session.config();
        Work {
            mode: config.mode,
            level: config.level,
            kontra: config.kontra,
            seed: session.seed(),
            number: session.number().saturating_add(ahead),
        }
    }
}

/// A hand evaluation: deal, seat and how well it is done.
type Key = (u64, usize, Level);

#[derive(Default)]
struct Memory {
    /// Seats whose auction was worked out to the end.
    evaluated: HashSet<Key>,
    plans: HashMap<Key, Plan>,
    /// Seats whose hand evaluation took too long: they bid by rules of thumb,
    /// so the table waits once per auction and not at every call.
    late: HashSet<Key>,
    sure: SureGames,
    /// What a stopped search for sure games had already found.
    partial: HashMap<(u64, usize), SureGame>,
    /// Deal prepared last and how to stop that.
    preparing: Option<(u64, Cancel)>,
}

impl Memory {
    /// Drops what belongs to other deals once it has become much.
    fn tidy(&mut self, deal: u64) {
        if self.evaluated.len() + self.plans.len() + self.late.len() + self.partial.len() > 32 {
            self.evaluated.retain(|k| k.0 == deal);
            self.plans.retain(|k, _| k.0 == deal);
            self.late.retain(|k| k.0 == deal);
            self.partial.retain(|k, _| k.0 == deal);
        }
    }
}

/// The computer players of the app: the neural model and what was worked out
/// ahead. Shared between the decision thread and the preparing thread.
pub struct Players {
    model: Result<Arc<NeuralModel>, ModelError>,
    table: Mutex<Table>,
    memory: Mutex<Memory>,
    /// Held while a deal is worked out, so nothing is solved twice.
    solving: Mutex<()>,
}

fn lock<T>(mutex: &Mutex<T>) -> MutexGuard<'_, T> {
    mutex.lock().unwrap_or_else(|e| e.into_inner())
}

/// Decision threads: all cores but one, which stays free for the animation.
fn live_threads() -> NonZeroUsize {
    let cores = std::thread::available_parallelism().map_or(2, NonZeroUsize::get);
    NonZeroUsize::new(cores - 1).unwrap_or(NonZeroUsize::MIN)
}

/// Background threads: half of the cores.
fn spare_threads() -> NonZeroUsize {
    let cores = std::thread::available_parallelism().map_or(2, NonZeroUsize::get);
    NonZeroUsize::new(cores / 2).unwrap_or(NonZeroUsize::MIN)
}

/// Whether the computer player on `seat` knows every card. At the Mephisto
/// table the human's partner in defence plays fair; in God Mode the cards lie
/// open for everybody.
fn sees(session: &Session, seat: Seat) -> bool {
    let declarer = session.game().declarer();
    let human = seat_of(HUMAN, session.dealer());
    match session.config().mode {
        Mode::Classic => false,
        Mode::God => true,
        Mode::Mephisto => declarer.is_none_or(|d| d == human || d == seat),
    }
}

fn profile(level: Level) -> Profile {
    let plan = |samples, floor| Profile {
        plan: Some(Budget {
            samples,
            nodes_per_task: PLAN_NODES,
        }),
        bidding: Some(floor),
        ..Profile::RULES
    };
    match level {
        Level::Rookie => skat_ai::Level::Rookie.profile(),
        Level::Easy => plan(4, Profile::BID_EASY),
        Level::Medium => plan(4, Profile::BID_MEDIUM),
        Level::Strong => plan(6, Profile::BID_STRONG),
    }
}

impl Players {
    /// Players using the model file `bytes`; `expected` is its SHA-256.
    /// Without a usable model Medium and Strong play their cards by the rules
    /// of thumb.
    pub fn new(bytes: &[u8], expected: &[u8; 32]) -> Players {
        Players {
            model: NeuralModel::load(bytes, expected).map(Arc::new),
            table: Mutex::default(),
            memory: Mutex::default(),
            solving: Mutex::new(()),
        }
    }

    /// Whether the neural model is in use.
    pub fn has_model(&self) -> bool {
        self.model.is_ok()
    }

    /// The fair player of `level` on the seat of `player`, with or without
    /// hand evaluation before card play.
    fn fair(&self, level: Level, evaluates: bool, series: u64, player: usize) -> Box<dyn Player> {
        // Never derived from the deal seed alone: the player must not be able
        // to "know" the deal through its randomness.
        let full = profile(level);
        let classic = Opponent {
            profile: Profile {
                plan: full.plan.filter(|_| evaluates),
                ..full
            },
            seed: mix(mix(series, 3), player as u64),
        };
        let choice = match level {
            Level::Rookie | Level::Easy => return Box::new(classic),
            Level::Medium => PolicyLevel::Medium,
            Level::Strong => PolicyLevel::Strong,
        };
        Box::new(
            NeuralOpponent::new(self.model.clone(), classic).with_choice(Choice::Level(choice)),
        )
    }

    /// The decision of the computer player to move; `None` if the human is to
    /// move or the game is over. Blocks for up to some seconds.
    pub fn decide(&self, session: &Session) -> Option<Action> {
        let player = session.current().filter(|&p| p != HUMAN)?;
        let game = session.game();
        let config = session.config();
        with_max_threads(live_threads(), || {
            if config.mode != Mode::Classic {
                if game.current_seat().is_some_and(|seat| sees(session, seat)) {
                    return self.all_seeing(session.deal_id(), game);
                }
                return self.by_view(Level::Strong, session, player);
            }
            self.by_view(config.level, session, player)
        })
    }

    /// What the computer players say if the human wants to give up now; `None`
    /// while that is not possible. Blocks for up to some seconds.
    pub fn answer(&self, session: &Session) -> Option<Answer> {
        if !session.can_concede() {
            return None;
        }
        let (game, dealer) = (session.game(), session.dealer());
        let human = seat_of(HUMAN, dealer);
        let declares = game.declarer() == Some(human);
        let mut answer = Answer {
            refused: Vec::new(),
            agreed: None,
            stage: Stage::Plain,
        };
        if declares && game.view(human).hand.len() >= concede::FREE_CARDS {
            return Some(answer);
        }
        with_max_threads(live_threads(), || {
            // The declarer needs one defender, a defender the partner.
            for player in [1, 2] {
                let seat = seat_of(player, dealer);
                if game.declarer() == Some(seat) {
                    continue;
                }
                if self.gives_up(session, player, human, sees(session, seat)) {
                    answer.agreed = Some(player);
                    break;
                }
                answer.refused.push(player);
            }
            if answer.agreed.is_some() && !declares {
                answer.stage = concede::sure_stage(game);
            }
        });
        Some(answer)
    }

    /// Who of the computer players offers the human declarer the game now and
    /// what it would count; `None` if one of them still sees a chance. Nobody
    /// says so then: it would tell the human about the cards.
    pub fn offer(&self, session: &Session) -> Option<(usize, Stage)> {
        if !session.can_offer() {
            return None;
        }
        let first = session.current()?;
        with_max_threads(live_threads(), || {
            let agree = [first, 3 - first].into_iter().all(|player| {
                let seat = seat_of(player, session.dealer());
                // Who sees every card also waits until the game looks lost
                // without that: the human can still go wrong, and the moment
                // must not tell what they know.
                self.gives_up(session, player, seat, false)
                    && (!sees(session, seat) || self.gives_up(session, player, seat, true))
            });
            agree.then(|| (first, concede::sure_stage(session.game())))
        })
    }

    /// Whether `player` agrees that the seat `by` gives up the current game,
    /// judging from its own view or `seeing` every card.
    fn gives_up(&self, session: &Session, player: usize, by: Seat, seeing: bool) -> bool {
        let game = session.game();
        let seat = seat_of(player, session.dealer());
        let known = seeing.then(|| World::from_omniscient(&game.omniscient_view()));
        let trick = game.tricks().len() as u64;
        let seed = mix(mix(mix(session.seed(), 4), player as u64), trick);
        let seed = mix(seed, u64::from(session.number()));
        concede::agrees(&game.view(seat), by, known, seed)
    }

    fn by_view(&self, level: Level, session: &Session, player: usize) -> Option<Action> {
        let game = session.game();
        let seat = game.current_seat()?;
        let view = game.view(seat);
        let fair = self.fair(level, true, session.seed(), player);
        if view.phase == Phase::Spiel || level == Level::Rookie {
            return Some(fair.decide(&view, None)?.action);
        }
        let deal = session.deal_id();
        let key = (deal, seat.index(), level);
        if view.phase == Phase::Reizen && lock(&self.memory).late.contains(&key) {
            let quick = self.fair(level, false, session.seed(), player);
            return Some(quick.decide(&view, None)?.action);
        }
        // The auction of an evaluated seat is remembered by Grand-Coach.
        let auction = matches!(view.phase, Phase::Reizen | Phase::SkatAufnahme);
        let planned = || self.planned(&view, key);
        let known = || match auction {
            true => lock(&self.memory).evaluated.contains(&key),
            false => planned().is_some(),
        };
        let start = Instant::now();
        // After the auction nobody needs the preparation of this deal.
        let patience = if auction {
            PATIENCE / 2
        } else {
            Duration::ZERO
        };
        let guard = self.take_over(deal, patience, known);
        if let Some(action) = planned() {
            return Some(action);
        }
        let start = guard.as_ref().map_or_else(Instant::now, |_| start);
        let cancel = Cancel::with_deadline(start + PATIENCE);
        let action = fair.decide(&view, Some(&cancel))?.action;
        if view.phase == Phase::Reizen && cancel.is_cancelled() {
            let mut memory = lock(&self.memory);
            memory.tidy(deal);
            memory.late.insert(key);
        }
        Some(action)
    }

    /// The prepared discard or announcement if it fits what happened since.
    fn planned(&self, view: &PlayerView, key: Key) -> Option<Action> {
        let plan = lock(&self.memory).plans.get(&key).copied()?;
        let action = match view.phase {
            Phase::Druecken => Action::Discard(plan.discard?),
            Phase::Ansage if view.own_skat == plan.discard => Action::Announce(plan.announcement),
            _ => return None,
        };
        let fits = plan.covers >= view.bid
            && plan.discard.is_none() == (view.hand_game == Some(true))
            && view.legal_actions.contains(&action);
        fits.then_some(action)
    }

    fn all_seeing(&self, deal: u64, game: &Game) -> Option<Action> {
        let seat = game.current_seat()?;
        if game.phase() == Phase::Spiel {
            let cancel = Cancel::with_deadline(Instant::now() + CARD_PATIENCE);
            return lock(&self.table).play(deal, game, Some(&cancel));
        }
        let sure = self.sure(deal, seat);
        let legal = game.legal_actions();
        let action = match (game.phase(), sure) {
            (Phase::Reizen, _) => mephisto::bid(game, sure.map_or(0, |s| s.value)),
            (Phase::SkatAufnahme, Some(s)) if s.discard.is_none() => Action::Hand,
            (Phase::SkatAufnahme, _) => Action::TakeSkat,
            (
                Phase::Druecken,
                Some(SureGame {
                    discard: Some(skat),
                    ..
                }),
            ) => Action::Discard(skat),
            (Phase::Ansage, Some(s)) => Action::Announce(s.announcement),
            _ => return skat_ai::BaselineOpponent.decide(&game.view(seat)),
        };
        if legal.contains(&action) {
            Some(action)
        } else {
            skat_ai::BaselineOpponent.decide(&game.view(seat))
        }
    }

    /// The best sure game of `seat`, from memory or worked out now. The answer
    /// is final even if time ran out, so the whole auction follows one limit.
    fn sure(&self, deal: u64, seat: Seat) -> Option<SureGame> {
        let known = || lock(&self.memory).sure.get(deal, seat);
        let start = Instant::now();
        let _guard = self.take_over(deal, SURE_PATIENCE / 2, || known().is_some());
        if let Some(known) = known() {
            return known;
        }
        let cancel = Cancel::with_deadline(start + SURE_PATIENCE);
        let found = mephisto::sure_game(&Deal::from_seed(deal), seat, Some(&cancel));
        let mut memory = lock(&self.memory);
        // Running out of time only misses games, so each find is good.
        let earlier = memory.partial.remove(&(deal, seat.index()));
        let sure = found.into_iter().chain(earlier).max_by_key(|s| s.value);
        memory.sure.insert(deal, seat, sure);
        sure
    }

    /// The right to solve, for the table; `None` as soon as the answer is
    /// `known`. A preparation of another deal is stopped at once, one of this
    /// `deal` after `patience`.
    fn take_over(
        &self,
        deal: u64,
        patience: Duration,
        known: impl Fn() -> bool,
    ) -> Option<MutexGuard<'_, ()>> {
        if let Some((other, cancel)) = &lock(&self.memory).preparing
            && *other != deal
        {
            cancel.cancel();
        }
        let until = Instant::now() + patience;
        while !known() {
            match self.solving.try_lock() {
                Ok(guard) => return Some(guard),
                Err(TryLockError::Poisoned(e)) => return Some(e.into_inner()),
                Err(TryLockError::WouldBlock) => {
                    if Instant::now() >= until {
                        self.stop();
                    }
                    std::thread::sleep(Duration::from_millis(4));
                }
            }
        }
        None
    }

    /// Stops any preparation.
    pub fn stop(&self) {
        if let Some((_, cancel)) = &lock(&self.memory).preparing {
            cancel.cancel();
        }
    }

    /// Works out the decisions before card play of both computer players.
    /// Meant for a background thread; returns early if the table needs the
    /// processor or after [`Players::stop`]. What is known already is not
    /// worked out again.
    pub fn prepare(&self, work: &Work) {
        let Work {
            mode, level, seed, ..
        } = *work;
        if mode == Mode::Classic && level == Level::Rookie {
            return;
        }
        let deal = deal_seed(seed, work.number);
        let cancel = Cancel::new();
        {
            let mut memory = lock(&self.memory);
            memory.tidy(deal);
            if let Some((_, old)) = memory.preparing.replace((deal, cancel.clone())) {
                old.cancel();
            }
        }
        let rules = RuleConfig {
            kontra_re: work.kontra,
        };
        let game = Game::new(deal, rules);
        let dealer = dealer_of(seed, work.number);
        with_max_threads(spare_threads(), || {
            // In the order of their first calls.
            for seat in [Seat::Mittelhand, Seat::Vorhand, Seat::Hinterhand] {
                let player = player_of(seat, dealer);
                if player == HUMAN {
                    continue;
                }
                let _guard = lock(&self.solving);
                if cancel.is_cancelled() {
                    return;
                }
                if mode == Mode::Classic {
                    let key = (deal, seat.index(), level);
                    if lock(&self.memory).evaluated.contains(&key) {
                        continue;
                    }
                    let fair = self.fair(level, true, seed, player);
                    let plan = plan(&*fair, &game, seat, &cancel);
                    if !cancel.is_cancelled() {
                        let mut memory = lock(&self.memory);
                        memory.evaluated.insert(key);
                        memory.plans.extend(plan.map(|p| (key, p)));
                    }
                } else if lock(&self.memory).sure.get(deal, seat).is_none() {
                    let sure = mephisto::sure_game(&Deal::from_seed(deal), seat, Some(&cancel));
                    let mut memory = lock(&self.memory);
                    if !cancel.is_cancelled() {
                        memory.sure.insert(deal, seat, sure);
                    } else if let Some(sure) = sure {
                        memory.partial.insert((deal, seat.index()), sure);
                    }
                }
            }
        });
    }
}

/// Plays the auction of `seat` and, if it wants to play, its way to the
/// announcement at 18. Grand-Coach keeps the bidding samples itself.
fn plan(fair: &dyn Player, game: &Game, seat: Seat, cancel: &Cancel) -> Option<Plan> {
    let mut game = game.clone();
    let others: &[Action] = match seat {
        Seat::Vorhand => &[Action::Bid(18)],
        Seat::Mittelhand => &[],
        Seat::Hinterhand => &[Action::Pass],
    };
    for &action in others {
        game.apply(action).ok()?;
    }
    while game.phase() != Phase::Spiel {
        let action = if game.current_seat()? != seat {
            Action::Pass
        } else {
            let action = fair.decide(&game.view(seat), Some(cancel))?.action;
            if action == Action::Pass || cancel.is_cancelled() {
                return None;
            }
            action
        };
        game.apply(action).ok()?;
    }
    let (contract, view) = (game.contract()?, game.view(seat));
    Some(Plan {
        discard: view.own_skat.filter(|_| !contract.hand),
        announcement: Announcement {
            game: contract.game,
            schneider: contract.schneider,
            schwarz: contract.schwarz,
            ouvert: contract.ouvert,
        },
        covers: covers(contract, view.hand, view.own_skat),
    })
}

/// The value the declarer can rely on with what it knows.
fn covers(contract: Contract, hand: CardSet, skat: Option<CardSet>) -> u16 {
    if let Some(value) = contract.null_value() {
        return value;
    }
    match skat {
        Some(skat) if !contract.hand => {
            let base = contract.game.base_value().unwrap_or(0);
            base * (1 + spitzen(contract.game, hand | skat).map_or(0, |s| u16::from(s.count)))
        }
        _ => sure_value(contract.game, true, contract.ouvert, hand),
    }
}
