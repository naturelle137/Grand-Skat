// SPDX-License-Identifier: EUPL-1.2
//! Series bookkeeping: what is hidden, saving, dealing and Bock rounds.

mod common;

use common::{config, finish, human, players};
use grand_skat_engine::{Level, Mode, Scoring, Session};

#[test]
fn hidden_cards_stay_hidden() {
    let players = players();
    for seed in 0..40 {
        let mut session = Session::new(config(Mode::Classic, Level::Rookie), seed);
        while let Some(player) = session.current() {
            let view = session.view();
            let ouvert = view.contract.as_ref().is_some_and(|c| c.ouvert);
            for other in 1..3 {
                let shown = ouvert && view.declarer == Some(other);
                assert!(view.open[other].is_none() || shown, "seed {seed}");
            }
            let own_discard = view.declarer == Some(0) && view.hand_game == Some(false);
            assert!(view.skat.is_none() || own_discard, "seed {seed}");
            assert_eq!(
                view.legal.cards.is_empty(),
                player != 0
                    || view.phase != "play"
                    || view.legal.re_question
                    || view.legal.kontra_question
            );
            let action = players.decide(&session).unwrap_or_else(|| human(&session));
            session.act(action).unwrap();
        }
        assert!(session.view().result.is_some() || session.view().phase == "passedOut");
    }
}

#[test]
fn a_series_survives_saving_at_every_step() {
    let players = players();
    let mut session = Session::new(config(Mode::Classic, Level::Rookie), 21);
    for _ in 0..4 {
        loop {
            let mut copy = Session::restore(&session.save()).expect("own save");
            let (mut a, mut b) = (session.view(), copy.view());
            (a.version, b.version) = (0, 0);
            assert_eq!(a, b);
            let Some(_) = session.current() else { break };
            let action = players.decide(&session).unwrap_or_else(|| human(&session));
            copy.act(action).unwrap();
            session.act(action).unwrap();
        }
        assert!(session.next_deal());
    }
}

#[test]
fn damaged_saves_are_refused() {
    let save = Session::new(config(Mode::Classic, Level::Easy), 1).save();
    assert!(Session::restore(&save).is_some());
    for bad in [
        "",
        "{}",
        &save.replace("\"number\":1", "\"number\":2"),
        &save.replace("\"save\":1", "\"save\":9"),
        &save.replace("\"history\":[]", "\"history\":[\"play:3\"]"),
    ] {
        assert!(Session::restore(bad).is_none(), "{bad}");
    }
}

#[test]
fn everybody_deals_in_turn_and_the_series_ends() {
    let players = players();
    let mut c = config(Mode::Classic, Level::Rookie);
    c.games = 6;
    let mut session = Session::new(c, 33);
    let mut dealers = vec![session.dealer()];
    assert!(!session.next_deal(), "the first game is not finished");
    finish(&mut session, &players);
    while session.next_deal() {
        dealers.push(session.dealer());
        finish(&mut session, &players);
    }
    assert!(session.is_over());
    assert_eq!(dealers.len(), 6);
    assert!(dealers.windows(2).all(|w| w[1] == (w[0] + 1) % 3));
}

#[test]
fn bock_rounds_double_exactly_their_games() {
    let players = players();
    let mut seen = 0;
    for seed in 0..12 {
        let mut c = config(Mode::Classic, Level::Rookie);
        c.scoring = Scoring::Pub;
        let mut session = Session::new(c, seed);
        let mut left = 0_u32;
        for _ in 0..24 {
            assert_eq!(session.is_bock(), left > 0);
            finish(&mut session, &players);
            let view = session.view();
            if let Some(result) = &view.result {
                assert_eq!(result.bock, left > 0);
                let sign = if result.won { 1 } else { -2 };
                let factor = (result.kontra * if left > 0 { 2 } else { 1 }) as i32;
                let expected = sign * i32::from(result.scored) * factor;
                assert_eq!(
                    session.records().last().unwrap().points[view.declarer.unwrap()],
                    expected
                );
                left = left.saturating_sub(1);
                if result.bock_trigger.is_some() {
                    left += 3;
                    seen += 1;
                }
            }
            assert_eq!(view.bock_left, left);
            session.next_deal();
        }
    }
    assert!(seen > 3, "only {seen} Bock rounds");
}

#[test]
fn bock_is_off_when_not_chosen() {
    let players = players();
    let mut c = config(Mode::Classic, Level::Rookie);
    c.bock = false;
    let mut session = Session::new(c, 3);
    for _ in 0..60 {
        finish(&mut session, &players);
        assert!(!session.is_bock());
        session.next_deal();
    }
}
