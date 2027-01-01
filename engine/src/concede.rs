// SPDX-License-Identifier: EUPL-1.2

//! Giving up a game before its end (ISkO 4.4.1 to 4.4.3): the defenders make
//! the declarer a present of it, or the declarer gives in.
//!
//! The human asks, the computer players answer from what their seat may know:
//! they deal the hidden cards many times as the auction and the play so far
//! allow and look at how each deal ends with perfect play. A partner agrees
//! if the defence has practically no deal left to win. A defender lets the
//! declarer go unless Schneider is more likely than not. Two computer
//! defenders offer the human the game if each of them would agree.

use std::sync::atomic::{AtomicU64, AtomicUsize, Ordering};
use std::time::{Duration, Instant};

use rand_chacha::ChaCha8Rng;
use rand_chacha::rand_core::{Rng, SeedableRng};
use serde::{Deserialize, Serialize};
use skat_analysis::double_dummy::{AugenClass, Position, Solver, Stakes, TrickClass};
use skat_analysis::evidence::{Evidence, bidding_cards};
use skat_analysis::sampling::{HiddenCards, World};
use skat_analysis::{Cancel, Meter, declarer, max_threads};
use skat_core::{Game, GameOutcome, GameResult, GameType, PlayerView, Seat, settle, spitzen};

/// Deals looked at; if no more are possible, all of them.
const DEALS: usize = 48;
/// Random deals tried for one in which the declarer would play this game.
const TRIES: usize = 40;
/// Search nodes per deal.
const NODES: u64 = 20_000_000;
/// Longest time for one answer. A deal not solved by then counts against
/// giving up.
const PATIENCE: Duration = Duration::from_secs(4);
/// A partner gives up at most this share of won deals, in percent.
const HOPE: u64 = 5;
/// Defenders play on if Schneider is likelier than this, in percent.
const SCHNEIDER: u64 = 50;
/// With so many cards in hand the declarer needs nobody's consent.
pub const FREE_CARDS: usize = 9;

/// How high a game given up counts.
#[derive(Clone, Copy, Debug, PartialEq, Eq, PartialOrd, Ord, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum Stage {
    /// As announced.
    Plain,
    /// With Schneider.
    Schneider,
    /// With Schwarz.
    Schwarz,
}

/// What the computer players say to giving up.
#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct Answer {
    /// Players who want to play on, in the order asked.
    pub refused: Vec<usize>,
    /// Who agrees; `None` with no refusal if nobody had to be asked.
    pub agreed: Option<usize>,
    /// What the declarer would have reached for sure.
    pub stage: Stage,
}

impl Answer {
    /// The game is over.
    pub fn accepted(&self) -> bool {
        self.agreed.is_some() || self.refused.is_empty()
    }
}

/// The result of `game` in card play once `by` gives it up. A declarer who
/// needs a higher stage than `stage` (announced or overbid) gets it unless
/// the defenders already prevented it (ISkO 4.1.5).
pub fn result(game: &Game, by: Seat, stage: Stage) -> Option<GameResult> {
    let (declarer, contract) = (game.declarer()?, game.contract()?);
    let all = game.omniscient_view();
    let dealt = all.original_hands[declarer.index()] | all.original_skat;
    let settled = |augen, tricks, played| {
        settle(&GameOutcome {
            declarer,
            contract,
            bid: game.bid(),
            spitzen: spitzen(contract.game, dealt),
            declarer_augen: augen,
            declarer_tricks: tricks,
            tricks_played: played,
            kontra: game.kontra(),
        })
    };
    if by == declarer {
        // What is won already stays won (ISkO 4.1.3).
        let own = || game.tricks().iter().filter(|t| t.winner == declarer);
        let augen = all.skat.augen() + own().map(|t| t.augen()).sum::<u8>();
        let now = settled(augen, own().count() as u8, 10);
        if contract.game != GameType::Null && now.won {
            return Some(now);
        }
        // One trick loses a Null game; elsewhere it only rules out Schwarz.
        return Some(settled(31, 1, 10));
    }
    if contract.game == GameType::Null {
        return Some(settled(0, 0, 10));
    }
    let theirs = || game.tricks().iter().filter(|t| t.winner != declarer);
    let possible = |stage| match stage {
        Stage::Plain => true,
        Stage::Schneider => theirs().map(|t| t.augen()).sum::<u8>() <= 30,
        Stage::Schwarz => theirs().next().is_none(),
    };
    let at = |stage| match stage {
        Stage::Plain => settled(61, 5, 10),
        Stage::Schneider => settled(90, 5, 10),
        Stage::Schwarz => settled(120, 10, 10),
    };
    [Stage::Plain, Stage::Schneider, Stage::Schwarz]
        .into_iter()
        .filter(|&s| s >= stage && possible(s))
        .map(at)
        .find(|r| r.won)
        .or_else(|| Some(at(stage)))
}

/// The stage the declarer reaches against any defence from here on.
pub fn sure_stage(game: &Game) -> Stage {
    let Some(position) = Position::from_omniscient(&game.omniscient_view()) else {
        return Stage::Plain;
    };
    let mut meter = Meter::new(
        NODES,
        Some(Cancel::with_deadline(Instant::now() + PATIENCE)),
    );
    match Solver::new(position.game, position.declarer).solve(&position, &mut meter) {
        Ok(value) if value.tricks == TrickClass::All => Stage::Schwarz,
        Ok(value) if value.augen == Some(AugenClass::From90) => Stage::Schneider,
        _ => Stage::Plain,
    }
}

/// Whether the seat of `view` agrees that `by` gives up. An all-seeing
/// player passes the real `world` of the cards, a fair one `None`.
pub fn agrees(view: &PlayerView, by: Seat, world: Option<World>, seed: u64) -> bool {
    let (Some(declarer), Some(contract)) = (view.declarer, view.contract) else {
        return false;
    };
    let until = Instant::now() + PATIENCE;
    if by == declarer {
        // No higher stage to play for.
        if contract.game == GameType::Null || contract.schneider {
            return true;
        }
        return rarely(
            view,
            world,
            seed,
            until,
            SCHNEIDER,
            |solver, world, meter| {
                let position = position(view, world)?;
                Some(!solver.reaches_augen(&position, 31, meter).ok()?)
            },
        );
    }
    rarely(view, world, seed, until, HOPE, |solver, world, meter| {
        let position = position(view, world)?;
        let stakes = Stakes {
            contract,
            bid: view.bid,
            spitzen: spitzen(
                contract.game,
                bidding_cards(view, world, declarer) | world.skat,
            ),
            kontra: view.kontra,
        };
        let value = solver.solve(&position, meter).ok()?;
        Some(!value.settle(declarer, &stakes).won)
    })
}

/// Whether at most `percent` of the possible deals have a property. Ends as
/// soon as that is clear; `None` counts like the property.
fn rarely(
    view: &PlayerView,
    world: Option<World>,
    seed: u64,
    until: Instant,
    percent: u64,
    has: impl Fn(&mut Solver, &World, &mut Meter) -> Option<bool> + Sync,
) -> bool {
    let (Some(declarer), Some(contract)) = (view.declarer, view.contract) else {
        return false;
    };
    let deals = match world {
        Some(world) => vec![(world, 1)],
        None => deals(view, seed, until - PATIENCE / 2),
    };
    let total: u64 = deals.iter().map(|d| d.1).sum();
    let limit = total * percent / 100;
    let (next, found) = (AtomicUsize::new(0), AtomicU64::new(0));
    std::thread::scope(|scope| {
        for _ in 0..max_threads().clamp(1, deals.len().max(1)) {
            scope.spawn(|| {
                let mut solver = Solver::new(contract.game, declarer);
                while let Some((world, weight)) = deals.get(next.fetch_add(1, Ordering::Relaxed)) {
                    let mut meter = Meter::new(NODES, Some(Cancel::with_deadline(until)));
                    if has(&mut solver, world, &mut meter).unwrap_or(true)
                        && found.fetch_add(*weight, Ordering::Relaxed) + weight > limit
                    {
                        next.store(deals.len(), Ordering::Relaxed);
                    }
                }
            });
        }
    });
    total > 0 && found.into_inner() <= limit
}

/// Deals the seat of `view` must reckon with, and how much each counts.
/// After `until` they are drawn without asking how the declarer would play.
fn deals(view: &PlayerView, seed: u64, until: Instant) -> Vec<(World, u64)> {
    let Ok(hidden) = HiddenCards::from_view(view) else {
        return Vec::new();
    };
    let evidence = Evidence::new(view);
    let weight = |world: &World, factor: f64| (evidence.weight(world) * factor * 1e6) as u64 + 1;
    if let Some(all) = hidden.enumerate(DEALS) {
        // Nobody bids exactly by the book, so no deal is ruled out.
        let factor = |world: &World| 0.2 + 0.8 * declarer::likelihood(view, world);
        return all
            .into_iter()
            .map(|w| (w, weight(&w, factor(&w))))
            .collect();
    }
    let mut rng = ChaCha8Rng::seed_from_u64(seed);
    (0..DEALS)
        .map(|i| {
            let world = if i % declarer::UNIFORM_EVERY == 0 || Instant::now() >= until {
                hidden.sample(&mut rng)
            } else {
                plausible(view, &hidden, &mut rng)
            };
            (world, weight(&world, 1.0))
        })
        .collect()
}

/// A deal in which the declarer would have bid and announced like this.
fn plausible(view: &PlayerView, hidden: &HiddenCards, rng: &mut ChaCha8Rng) -> World {
    let mut best = (0.0, hidden.sample(rng));
    for _ in 0..TRIES {
        let world = hidden.sample(rng);
        let likelihood = declarer::likelihood(view, &world);
        if f64::from(rng.next_u32()) < likelihood * f64::from(u32::MAX) {
            return world;
        }
        if likelihood > best.0 {
            best = (likelihood, world);
        }
    }
    best.1
}

fn position(view: &PlayerView, world: &World) -> Option<Position> {
    let declarer = view.declarer?;
    let won = || view.tricks.iter().filter(|t| t.winner == declarer);
    Some(Position {
        game: view.contract?.game,
        declarer,
        hands: world.hands,
        skat: world.skat,
        trick: view.current_trick,
        declarer_augen: won().map(|t| t.augen()).sum(),
        declarer_tricks: won().count() as u8,
        tricks_played: view.tricks.len() as u8,
    })
}
