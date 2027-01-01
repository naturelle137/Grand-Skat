// SPDX-License-Identifier: EUPL-1.2

//! The all-seeing opponents of the Mephisto and God Mode tables.
//!
//! Same idea as Grand-Coach's Mephisto (it bids only games it wins against
//! any defence and plays cards double-dummy), but arranged for slow tablets:
//! the best sure game of a seat is solved once per deal, possibly before the
//! deal is shown ([`sure_game`]), and every card of a game reuses one
//! transposition table ([`Table`]).

use std::collections::HashMap;
use std::sync::Mutex;
use std::sync::atomic::{AtomicUsize, Ordering};

use skat_ai::BaselineOpponent;
use skat_analysis::double_dummy::{DdValue, Position, Solver, Stakes, TrickClass};
use skat_analysis::{Cancel, Meter, max_threads, policy};
use skat_core::{
    Action, Announcement, Card, CardSet, Contract, Deal, Game, GameType, KontraLevel, Phase, Rank,
    Seat, Suit, Trick, spitzen,
};

/// Search nodes per game type while looking for a sure game. Running out
/// only makes the search miss a game, never claim a wrong one.
const SURE_NODES: u64 = 6_000_000;
/// Search nodes for one card decision.
const CARD_NODES: u64 = 100_000_000;
/// Search nodes for choosing by Augen among the cards that keep the result.
const AUGEN_NODES: u64 = 1_000_000;
/// Discards tried for a higher win level once a winning one is known.
const RAISE_TRIES: usize = 10;

/// A game its declarer wins against any defence.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct SureGame {
    /// The cards put into the Skat; `None` for a Hand game.
    pub discard: Option<CardSet>,
    /// The announcement.
    pub announcement: Announcement,
    /// Game value, the highest bid it covers.
    pub value: u16,
}

const GAMES: [GameType; 6] = [
    GameType::Grand,
    GameType::Farbe(Suit::Kreuz),
    GameType::Farbe(Suit::Pik),
    GameType::Farbe(Suit::Herz),
    GameType::Farbe(Suit::Karo),
    GameType::Null,
];

/// The most valuable sure game of `seat` in `deal`; `None` if there is none
/// (or none was found within the node budget).
pub fn sure_game(deal: &Deal, seat: Seat, cancel: Option<&Cancel>) -> Option<SureGame> {
    let next = AtomicUsize::new(0);
    let best = Mutex::new(None::<SureGame>);
    let keep = |found: SureGame| {
        let mut best = best.lock().unwrap_or_else(|e| e.into_inner());
        if best.is_none_or(|b| found.value > b.value) {
            *best = Some(found);
        }
    };
    std::thread::scope(|scope| {
        for _ in 0..max_threads().clamp(1, GAMES.len()) {
            scope.spawn(|| {
                while let Some(&game) = GAMES.get(next.fetch_add(1, Ordering::Relaxed)) {
                    sure_in(deal, seat, game, cancel, &keep);
                }
            });
        }
    });
    best.into_inner().unwrap_or_else(|e| e.into_inner())
}

fn sure_in(
    deal: &Deal,
    seat: Seat,
    game: GameType,
    cancel: Option<&Cancel>,
    keep: &impl Fn(SureGame),
) {
    let mut solver = Solver::new(game, seat);
    let mut meter = Meter::new(SURE_NODES, cancel.cloned());
    let twelve = deal.hand(seat) | deal.skat();
    let mut value = |skat: CardSet, hand: bool| -> Option<SureGame> {
        let mut hands = Seat::ALL.map(|s| deal.hand(s));
        hands[seat.index()] = twelve - skat;
        let position = Position {
            game,
            declarer: seat,
            hands,
            skat,
            trick: Trick::default(),
            declarer_augen: 0,
            declarer_tricks: 0,
            tricks_played: 0,
        };
        let solved = solver.solve(&position, &mut meter).ok()?;
        let announcement = announcement(game, hand, &solved);
        let result = solved.settle(
            seat,
            &Stakes {
                contract: Contract::new(announcement, hand),
                bid: 0,
                spitzen: spitzen(game, twelve),
                kontra: KontraLevel::None,
            },
        );
        result.won.then_some(SureGame {
            discard: (!hand).then_some(skat),
            announcement,
            value: result.game_value,
        })
    };
    if let Some(found) = value(deal.skat(), true) {
        keep(found);
    }
    let mut tries = usize::MAX;
    for skat in discards(game, twelve) {
        if tries == 0 || cancel.is_some_and(Cancel::is_cancelled) {
            return;
        }
        tries = tries.saturating_sub(1);
        if let Some(found) = value(skat, false) {
            keep(found);
            // Null has one value; other games may still reach Schneider.
            if game == GameType::Null {
                return;
            }
            tries = tries.min(RAISE_TRIES);
        }
    }
}

/// The highest announcement the solved value guarantees.
fn announcement(game: GameType, hand: bool, solved: &DdValue) -> Announcement {
    let plain = Announcement::plain(game);
    if game == GameType::Null {
        // The defence already sees every card in the solution.
        return Announcement {
            ouvert: true,
            ..plain
        };
    }
    if !hand {
        return plain;
    }
    let all = solved.tricks == TrickClass::All;
    let schneider = all || solved.augen == Some(skat_analysis::double_dummy::AugenClass::From90);
    Announcement {
        schneider,
        schwarz: all,
        ouvert: all,
        ..plain
    }
}

/// Discards worth trying, most promising first: the rule-of-thumb pair, then
/// pairs of side cards that clear a suit or bring Augen home. Trumps only if
/// nothing else is left.
fn discards(game: GameType, twelve: CardSet) -> Vec<CardSet> {
    let rule = policy::discard_for(game, twelve);
    let cards: Vec<Card> = twelve.iter().collect();
    let side: Vec<Card> = cards
        .iter()
        .copied()
        .filter(|&c| !game.is_trump(c))
        .collect();
    let pool = if side.len() >= 2 { side } else { cards };
    let score = |skat: CardSet| -> i32 {
        let rest = twelve - skat;
        skat.iter()
            .map(|c| {
                let suit = c.suit().cards() - game.trumps();
                let left = (rest & suit).len() as i32;
                if game == GameType::Null {
                    return i32::from(c.rank().index());
                }
                let ace = if c.rank() == Rank::Ass { -30 } else { 0 };
                i32::from(c.augen()) + ace + if left == 0 { 12 } else { -4 * left }
            })
            .sum()
    };
    let mut pairs = Vec::with_capacity(66);
    for (i, &a) in pool.iter().enumerate() {
        for &b in &pool[i + 1..] {
            pairs.push(CardSet::single(a) | CardSet::single(b));
        }
    }
    pairs.sort_by_key(|&p| (p != rule, -score(p)));
    if !pairs.contains(&rule) {
        pairs.insert(0, rule);
    }
    pairs
}

/// Bid, hold or pass up to `limit`.
pub fn bid(game: &Game, limit: u16) -> Action {
    policy::bid(limit, game.bid(), &game.legal_actions())
}

/// Solver kept between the cards of one game.
#[derive(Default)]
pub struct Table(Option<(u64, GameType, Seat, Solver)>);

impl Table {
    /// The card, Kontra or Re of the seat to move, with every hand known.
    /// `deal` identifies the game the table belongs to.
    pub fn play(&mut self, deal: u64, game: &Game, cancel: Option<&Cancel>) -> Option<Action> {
        let view = game.view(game.current_seat()?);
        let rules = BaselineOpponent.decide(&view)?;
        if game.phase() != Phase::Spiel {
            return Some(rules);
        }
        let position = Position::from_omniscient(&game.omniscient_view())?;
        let declarer = position.declarer;
        let fits =
            |t: &(u64, GameType, Seat, Solver)| (t.0, t.1, t.2) == (deal, position.game, declarer);
        if !self.0.as_ref().is_some_and(fits) {
            self.0 = Some((
                deal,
                position.game,
                declarer,
                Solver::new(position.game, declarer),
            ));
        }
        let solver = &mut self.0.as_mut()?.3;
        let mut meter = Meter::new(CARD_NODES, cancel.cloned());
        let legal = &view.legal_actions;
        let Ok(value) = solver.solve(&position, &mut meter) else {
            return Some(rules);
        };
        let wins = wins(&position, &value);
        if legal.contains(&Action::Re) {
            return Some(if wins { Action::Re } else { Action::KeinRe });
        }
        if legal.contains(&Action::Kontra) {
            if !wins {
                return Some(Action::Kontra);
            }
            if legal.contains(&Action::KeinKontra) {
                return Some(Action::KeinKontra);
            }
        }
        // Any card that keeps the value is optimal; the rule of thumb picks
        // among them so that equal cards still look sensible.
        let first = match rules {
            Action::Play(card) => Some(card),
            _ => None,
        };
        let cards = position.legal_cards();
        let others = cards.iter().filter(|&c| Some(c) != first);
        let order: Vec<Card> = first.into_iter().chain(others).collect();
        if let &[only] = order.as_slice() {
            return Some(Action::Play(only));
        }
        let mut keeps = |child: &Position| {
            if child.is_over() {
                // Only Null ends early: with a trick of the declarer.
                return Ok(value.tricks == TrickClass::Some);
            }
            solver.solve(child, &mut meter).map(|v| v == value)
        };
        let children = order.iter().map(|&card| {
            let mut child = position;
            child.play(card);
            (card, child)
        });
        let mut good = Vec::new();
        for (card, child) in children {
            match keeps(&child) {
                Ok(true) => good.push((card, child)),
                Ok(false) => {}
                Err(_) => break,
            }
        }
        let card = if good.len() > 1 && position.game != GameType::Null {
            best_by_augen(solver, &position, &good, cancel)
        } else {
            None
        };
        card.or(good.first().map(|&(card, _)| card))
            .or(order.first().copied())
            .map(Action::Play)
    }
}

/// The first of the `good` cards that also costs no Augen; `None` if finding
/// it takes too long. Without this a player gives away tens as soon as they
/// do not change the result.
fn best_by_augen(
    solver: &mut Solver,
    position: &Position,
    good: &[(Card, Position)],
    cancel: Option<&Cancel>,
) -> Option<Card> {
    let mut meter = Meter::new(AUGEN_NODES, cancel.cloned());
    let best = solver.exact_augen(position, &mut meter).ok()?;
    let declares = position.to_move() == position.declarer;
    for (card, child) in good {
        let target = best + u8::from(!declares);
        if solver.reaches_augen(child, target, &mut meter).ok()? == declares {
            return Some(*card);
        }
    }
    None
}

fn wins(position: &Position, value: &DdValue) -> bool {
    match position.game {
        GameType::Null => value.tricks == TrickClass::None,
        _ => value.augen.is_some_and(|a| a.min() >= 61),
    }
}

/// Sure games by deal and seat, so a deal is solved only once.
#[derive(Default)]
pub struct SureGames(HashMap<(u64, usize), Option<SureGame>>);

impl SureGames {
    /// The stored answer for `seat` of `deal`.
    pub fn get(&self, deal: u64, seat: Seat) -> Option<Option<SureGame>> {
        self.0.get(&(deal, seat.index())).copied()
    }

    /// Stores an answer, dropping those of older deals.
    pub fn insert(&mut self, deal: u64, seat: Seat, game: Option<SureGame>) {
        if self.0.len() > 8 {
            self.0.retain(|&(d, _), _| d == deal);
        }
        self.0.insert((deal, seat.index()), game);
    }
}
