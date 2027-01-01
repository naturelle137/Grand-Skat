// SPDX-License-Identifier: EUPL-1.2

//! Points per player for both scoring systems, and the Bock rounds.

use skat_core::{GameResult, GameType, KontraLevel, Seat};

use crate::session::Scoring;

/// Deals in one Bock round: every player deals once.
pub const BOCK_ROUND: u32 = 3;

/// Points per seat (index: [`Seat::index`]).
///
/// Pub scoring writes only the declarer's game points; Seeger-Fabian adds 50
/// for a won and -50 for a lost game and 40 for each defender of a lost game.
/// A Bock game doubles the game points, not the Seeger-Fabian bonus.
pub fn points(result: &GameResult, scoring: Scoring, bock: bool) -> [i32; 3] {
    let declarer = result.outcome.declarer.index();
    let extra = if bock { result.score } else { 0 };
    let mut points = match scoring {
        Scoring::SeegerFabian => result.seeger_fabian(),
        Scoring::Pub => {
            let mut p = [0; 3];
            p[declarer] = result.score;
            p
        }
    };
    points[declarer] += extra;
    points
}

/// Why a Bock round follows a game, if it does: 60 to 60 Augen, any Re, a
/// successful Kontra or a won Grand Hand.
pub fn bock_trigger(result: &GameResult) -> Option<&'static str> {
    let outcome = &result.outcome;
    let contract = outcome.contract;
    if contract.game != GameType::Null && outcome.declarer_augen == 60 {
        Some("split")
    } else if outcome.kontra == KontraLevel::Re {
        Some("re")
    } else if outcome.kontra == KontraLevel::Kontra && !result.won {
        Some("kontra")
    } else if contract.game == GameType::Grand && contract.hand && result.won {
        Some("grandHand")
    } else {
        None
    }
}

/// Seat of `player` (0 human, 1 left, 2 right; clockwise) when `dealer` deals.
pub fn seat_of(player: usize, dealer: usize) -> Seat {
    Seat::from_index(player + 2 + 3 - dealer)
}

/// Inverse of [`seat_of`].
pub fn player_of(seat: Seat, dealer: usize) -> usize {
    (seat.index() + dealer + 1) % 3
}

#[cfg(test)]
mod tests {
    use super::*;
    use skat_core::{Announcement, Contract, GameOutcome, Spitzen, settle};

    fn result(augen: u8, kontra: KontraLevel) -> GameResult {
        settle(&GameOutcome {
            declarer: Seat::Mittelhand,
            contract: Contract::new(Announcement::plain(GameType::Grand), false),
            bid: 18,
            spitzen: Some(Spitzen {
                mit: true,
                count: 1,
            }),
            declarer_augen: augen,
            declarer_tricks: 6,
            tricks_played: 10,
            kontra,
        })
    }

    #[test]
    fn seats_rotate_clockwise() {
        for dealer in 0..3 {
            assert_eq!(seat_of(dealer, dealer), Seat::Hinterhand);
            assert_eq!(seat_of((dealer + 1) % 3, dealer), Seat::Vorhand);
            for player in 0..3 {
                assert_eq!(player_of(seat_of(player, dealer), dealer), player);
            }
        }
    }

    #[test]
    fn both_systems_and_bock() {
        let won = result(75, KontraLevel::None);
        assert_eq!(points(&won, Scoring::Pub, false), [0, 48, 0]);
        assert_eq!(points(&won, Scoring::SeegerFabian, false), [0, 98, 0]);
        assert_eq!(points(&won, Scoring::SeegerFabian, true), [0, 146, 0]);
        let lost = result(50, KontraLevel::Kontra);
        assert_eq!(points(&lost, Scoring::Pub, false), [0, -192, 0]);
        assert_eq!(points(&lost, Scoring::Pub, true), [0, -384, 0]);
        assert_eq!(points(&lost, Scoring::SeegerFabian, false), [40, -242, 40]);
    }

    #[test]
    fn bock_follows_a_split_a_re_and_a_lost_kontra() {
        assert_eq!(bock_trigger(&result(60, KontraLevel::None)), Some("split"));
        assert_eq!(bock_trigger(&result(59, KontraLevel::None)), None);
        assert_eq!(
            bock_trigger(&result(40, KontraLevel::Kontra)),
            Some("kontra")
        );
        assert_eq!(bock_trigger(&result(70, KontraLevel::Kontra)), None);
        assert_eq!(bock_trigger(&result(70, KontraLevel::Re)), Some("re"));
    }
}
