// SPDX-License-Identifier: EUPL-1.2
//! Helpers shared by the tests.
#![allow(dead_code)] // no test file uses all of it

use grand_skat_engine::{Config, Level, Mode, Players, Scoring, Session};
use skat_core::Action;

/// SHA-256 of the shipped model; the app passes the same value.
pub const MODEL_SHA256: &str = "6eeb33593eb1e0a8fc91eb2774488a3e9729fb28a45e76b8812e37bf569def75";

pub fn players() -> Players {
    let path = concat!(
        env!("CARGO_MANIFEST_DIR"),
        "/../app/src/main/assets/model/card-play.gcnn"
    );
    let mut hash = [0; 32];
    for (i, byte) in hash.iter_mut().enumerate() {
        *byte = u8::from_str_radix(&MODEL_SHA256[2 * i..2 * i + 2], 16).unwrap();
    }
    let players = Players::new(&std::fs::read(path).unwrap(), &hash);
    assert!(players.has_model(), "the shipped model must load");
    players
}

pub fn config(mode: Mode, level: Level) -> Config {
    Config {
        mode,
        level,
        scoring: Scoring::SeegerFabian,
        kontra: true,
        bock: true,
        games: 0,
    }
}

/// A human who follows the rules of thumb.
pub fn human(session: &Session) -> Action {
    let game = session.game();
    skat_ai::BaselineOpponent
        .decide(&game.view(game.current_seat().unwrap()))
        .unwrap()
}

/// Plays the current game to its end.
pub fn finish(session: &mut Session, players: &Players) {
    while let Some(player) = session.current() {
        let action = if player == 0 {
            human(session)
        } else {
            players
                .decide(session)
                .expect("a computer player always moves")
        };
        session.act(action).expect("only legal actions");
    }
}
