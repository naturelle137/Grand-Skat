// SPDX-License-Identifier: EUPL-1.2
//! Whole games with the real computer players.

mod common;

use common::{config, finish, human, players};
use grand_skat_engine::{Level, Mode, Session, Work};
use skat_analysis::Meter;
use skat_analysis::double_dummy::{AugenClass, Position, Solver};
use skat_core::{Action, GameType, Phase};

fn play(mode: Mode, level: Level, seed: u64, games: u32) -> Session {
    let players = players();
    let mut session = Session::new(config(mode, level), seed);
    for number in 1..=games {
        players.prepare(&Work::of(&session, 0));
        finish(&mut session, &players);
        assert_eq!(session.records().len() as u32, number);
        if number < games {
            assert!(session.next_deal());
        }
    }
    session
}

#[test]
fn rookie_series() {
    play(Mode::Classic, Level::Rookie, 1, 60);
}

#[test]
fn easy_series() {
    play(Mode::Classic, Level::Easy, 2, 3);
}

#[test]
fn medium_series() {
    play(Mode::Classic, Level::Medium, 3, 3);
}

#[test]
fn strong_series() {
    play(Mode::Classic, Level::Strong, 4, 2);
}

#[test]
fn mephisto_never_loses_as_declarer() {
    let session = play(Mode::Mephisto, Level::Easy, 5, 6);
    let declared: Vec<_> = session
        .records()
        .iter()
        .filter(|r| r.declarer.is_some_and(|d| d != 0))
        .collect();
    assert!(!declared.is_empty());
    assert!(declared.iter().all(|r| r.won), "{declared:?}");
}

#[test]
fn god_mode_shows_every_card() {
    let players = players();
    let mut session = Session::new(config(Mode::God, Level::Easy), 6);
    let view = session.view();
    assert!(
        view.open
            .iter()
            .all(|o| o.as_ref().is_some_and(|c| c.len() == 10))
    );
    assert_eq!(view.skat.as_ref().map(Vec::len), Some(2));
    finish(&mut session, &players);
}

#[test]
fn a_prepared_deal_gives_the_same_game() {
    let (ahead, live) = (players(), players());
    let c = config(Mode::Classic, Level::Easy);
    let mut a = Session::new(c, 11);
    let mut b = Session::new(c, 11);
    ahead.prepare(&Work::of(&a, 0));
    finish(&mut a, &ahead);
    finish(&mut b, &live);
    assert_eq!(a.records(), b.records());
}

#[test]
fn the_human_is_never_moved_by_the_computer() {
    let players = players();
    let mut session = Session::new(config(Mode::Classic, Level::Rookie), 8);
    while let Some(player) = session.current() {
        let decided = players.decide(&session);
        assert_eq!(decided.is_none(), player == 0);
        let action = decided.unwrap_or_else(|| human(&session));
        session.act(action).unwrap();
    }
}

#[test]
fn in_god_mode_no_computer_card_costs_a_point() {
    let players = players();
    let mut session = Session::new(config(Mode::God, Level::Easy), 9);
    let mut partner = 0;
    for _ in 0..8 {
        while let Some(player) = session.current() {
            let before = exact(&session);
            // The opening may be too much work for the last point.
            let opening = session.view().hand.len() == 10;
            let declarer = session.view().declarer;
            let action = players.decide(&session).unwrap_or_else(|| human(&session));
            let card = matches!(action, Action::Play(_));
            session.act(action).unwrap();
            if let (true, true, Some(before)) = (player != 0, card, before) {
                let after = exact(&session).unwrap_or(before);
                let class = |augen| opening.then(|| AugenClass::of(augen));
                let same =
                    before == after || class(before).is_some_and(|c| Some(c) == class(after));
                assert!(
                    same,
                    "{before} {after}, game {} {action:?}",
                    session.number()
                );
                partner += u32::from(!matches!(declarer, Some(0)) && declarer != Some(player));
            }
        }
        session.next_deal();
    }
    assert!(
        partner > 20,
        "the human's partner played only {partner} cards"
    );
}

/// Augen of the declarer under perfect play; `None` outside card play and
/// for Null.
fn exact(session: &Session) -> Option<u8> {
    let game = session.game();
    let position = Position::from_omniscient(&game.omniscient_view())
        .filter(|p| game.phase() == Phase::Spiel && p.game != GameType::Null)?;
    Solver::new(position.game, position.declarer)
        .exact_augen(&position, &mut Meter::unlimited())
        .ok()
}
