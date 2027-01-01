// SPDX-License-Identifier: EUPL-1.2
//! The JSON the app reads. `app/src/test` parses the same file strictly, so a
//! change on one side alone fails. Rewrite it with `UPDATE_FIXTURES=1`.

mod common;

use common::{config, human, players};
use grand_skat_engine::{Level, Mode, Session};

#[test]
fn the_app_reads_what_the_engine_writes() {
    let players = players();
    let mut lines = Vec::new();
    for (mode, seed) in [(Mode::Classic, 3), (Mode::God, 2)] {
        let mut session = Session::new(config(mode, Level::Rookie), seed);
        for _ in 0..3 {
            let mut phase = "";
            loop {
                let view = session.view();
                if view.phase != phase {
                    phase = view.phase;
                    lines.push(format!("view {}", serde_json::to_string(&view).unwrap()));
                }
                let Some(player) = session.current() else {
                    break;
                };
                let action = if player == 0 || mode == Mode::God {
                    human(&session)
                } else {
                    players.decide(&session).unwrap()
                };
                for event in session.act(action).unwrap() {
                    lines.push(format!("event {}", serde_json::to_string(&event).unwrap()));
                }
            }
            session.next_deal();
        }
    }
    let text = lines.join("\n") + "\n";
    let path = concat!(
        env!("CARGO_MANIFEST_DIR"),
        "/../app/src/test/resources/engine.txt"
    );
    if std::env::var_os("UPDATE_FIXTURES").is_some() {
        std::fs::write(path, &text).unwrap();
    }
    assert!(
        text == std::fs::read_to_string(path).unwrap(),
        "{path} is out of date"
    );
}
