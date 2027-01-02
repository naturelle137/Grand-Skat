// SPDX-License-Identifier: EUPL-1.2
//! Giving up: who agrees, what it costs, and saving.

mod common;

use common::{config, human, players};
use grand_skat_engine::concede::{FREE_CARDS, Stage};
use grand_skat_engine::{Answer, Level, Mode, Players, Session};
use skat_analysis::Meter;
use skat_analysis::double_dummy::{AugenClass, Position, Solver, TrickClass};
use skat_core::{Action, Card, GameType};

fn answer(refused: &[usize], agreed: Option<usize>, stage: Stage) -> Answer {
    Answer {
        refused: refused.to_vec(),
        agreed,
        stage,
    }
}

/// Plays until the human may give up, as declarer or not.
fn until_offer(session: &mut Session, players: &Players, declares: bool, tricks: usize) {
    for _ in 0..200 {
        while session.current().is_some() {
            let role = (session.view().declarer == Some(0)) == declares;
            if session.can_concede() && role && session.game().tricks().len() >= tricks {
                return;
            }
            step(session, players);
        }
        session.next_deal();
    }
    panic!("no such game");
}

fn step(session: &mut Session, players: &Players) {
    let action = players.decide(session).unwrap_or_else(|| human(session));
    session.act(action).unwrap();
}

/// Asks at every turn, plays on regardless and looks at the end.
fn a_partner_is_right(level: Level, seed: u64, games: u32) {
    let players = players();
    let mut session = Session::new(config(Mode::Classic, level), seed);
    let (mut agreed, mut wrong, mut lost) = (0, 0, 0);
    for _ in 0..games {
        let (mut gift, mut defended) = (false, false);
        while session.current().is_some() {
            if session.can_concede() && session.view().declarer != Some(0) {
                defended = true;
                gift = gift || players.answer(&session).unwrap().accepted();
            }
            step(&mut session, &players);
        }
        if defended {
            let declarer_won = session.result().unwrap().won;
            lost += u32::from(declarer_won);
            agreed += u32::from(gift);
            wrong += u32::from(gift && !declarer_won);
        }
        session.next_deal();
    }
    println!("{level:?}: {lost} lost, agreed to {agreed}, of these {wrong} wrongly");
    assert!(wrong * 10 <= agreed, "{wrong} of {agreed} could be won");
    assert!(agreed * 2 >= lost, "only {agreed} of {lost} lost games");
}

#[test]
fn a_rookie_partner_gives_up_only_lost_games() {
    a_partner_is_right(Level::Rookie, 77, 40);
}

#[test]
fn a_strong_partner_gives_up_only_lost_games() {
    a_partner_is_right(Level::Strong, 78, 12);
}

#[test]
fn who_sees_every_card_answers_exactly() {
    let players = players();
    let mut session = Session::new(config(Mode::God, Level::Easy), 5);
    let mut seen = [0; 2];
    for _ in 0..8 {
        while session.current().is_some() {
            let defends = session.view().declarer != Some(0);
            if defends && session.can_concede() && session.game().tricks().len() > 2 {
                let position = Position::from_omniscient(&session.game().omniscient_view());
                let position = position.unwrap();
                let value = Solver::new(position.game, position.declarer)
                    .solve(&position, &mut Meter::unlimited())
                    .unwrap();
                let wins = match position.game {
                    GameType::Null => value.tricks == TrickClass::None,
                    _ => value.augen >= Some(AugenClass::UpTo89),
                };
                // The all-seeing declarer neither overbids nor announces too much.
                let answer = players.answer(&session).unwrap();
                assert_eq!(answer.accepted(), wins);
                seen[usize::from(wins)] += 1;
                if wins && position.game != GameType::Null {
                    assert_eq!(
                        answer.stage >= Stage::Schneider,
                        value.augen == Some(AugenClass::From90)
                    );
                }
            }
            step(&mut session, &players);
        }
        session.next_deal();
    }
    assert!(seen[1] > 0, "{seen:?}");
}

#[test]
fn a_gift_ends_the_game_and_counts_as_won() {
    let players = players();
    let mut session = Session::new(config(Mode::Classic, Level::Rookie), 31);
    until_offer(&mut session, &players, false, 3);
    let (declarer, number) = (session.view().declarer.unwrap(), session.number());
    let before = session.totals();
    let events = session
        .act_text(r#"concede:{"refused":[],"agreed":2,"stage":"plain"}"#)
        .unwrap();
    let kinds: Vec<_> = events.iter().map(|e| (e.kind, e.player)).collect();
    assert_eq!(
        kinds,
        [("concede", Some(0)), ("agree", Some(2)), ("finish", None)]
    );
    let view = session.view();
    let result = view.result.as_ref().unwrap();
    assert!(result.won && result.conceded && !result.schneider);
    assert_eq!((view.phase, view.current), ("finished", None));
    assert!(view.legal.cards.is_empty() && !view.legal.concede);
    assert!(view.skat.is_some() && view.open.iter().all(Option::is_some));
    let record = session.records().last().unwrap();
    assert_eq!(record.points[declarer], i32::from(result.value) + 50);
    assert_eq!(
        session.totals()[declarer],
        before[declarer] + record.points[declarer]
    );
    // Nothing goes on, also not after a restart.
    assert!(session.act(human_card(&session)).is_err());
    let mut copy = Session::restore(&session.save()).unwrap();
    assert_eq!(copy.view().result, view.result);
    for s in [&mut session, &mut copy] {
        assert!(s.next_deal());
        assert_eq!(s.number(), number + 1);
        assert!(s.current().is_some() && !s.is_conceded());
    }
}

fn human_card(session: &Session) -> Action {
    let hand = session.game().omniscient_view().hands[0];
    Action::Play(hand.iter().next().unwrap())
}

#[test]
fn a_refusal_lasts_for_one_trick() {
    let players = players();
    let mut session = Session::new(config(Mode::Classic, Level::Rookie), 32);
    until_offer(&mut session, &players, false, 1);
    let trick = session.game().tricks().len();
    let (hand, cards) = (session.view().hand, session.view().legal.cards);
    let events = session.concede(&answer(&[1], None, Stage::Plain)).unwrap();
    assert_eq!(events.last().unwrap().kind, "refuse");
    for s in [&session, &Session::restore(&session.save()).unwrap()] {
        assert!(!s.can_concede() && !s.view().legal.concede);
        assert_eq!((&s.view().hand, &s.view().legal.cards), (&hand, &cards));
        assert!(players.answer(s).is_none());
    }
    assert!(
        session
            .concede(&answer(&[], Some(1), Stage::Plain))
            .is_err()
    );
    while session.game().tricks().len() == trick || session.current() != Some(0) {
        step(&mut session, &players);
    }
    assert!(session.can_concede());
}

#[test]
fn a_declarer_gives_in_freely_at_first_and_then_with_consent() {
    let players = players();
    let mut session = Session::new(config(Mode::Classic, Level::Rookie), 33);
    let (mut later, mut won) = ([0; 2], 0);
    for game in 0..40 {
        while session.current().is_some() {
            if session.can_concede() && session.view().declarer == Some(0) {
                let said = players.answer(&session).unwrap();
                let free = session.view().hand.len() >= FREE_CARDS;
                assert!(said.accepted() || !free);
                assert_eq!(said.refused.is_empty() && said.agreed.is_none(), free);
                assert_eq!(said.stage, Stage::Plain);
                if !free {
                    later[usize::from(said.accepted())] += 1;
                }
                let mut given = session.clone();
                given.concede(&said).unwrap();
                if said.accepted() {
                    let result = given.view().result.unwrap();
                    let contract = given.view().contract.unwrap();
                    // Only a game that is decided already stays won.
                    let cards = session.game().omniscient_view();
                    let tricks = session.game().tricks().iter();
                    let own = tricks.filter(|t| Some(t.winner) == session.game().declarer());
                    let augen = cards.skat.augen() + own.map(|t| t.augen()).sum::<u8>();
                    let plain = !contract.schneider && contract.game != "null";
                    if plain && !result.overbid {
                        assert_eq!(result.won, augen >= 61);
                        won += u32::from(result.won);
                    }
                    assert_eq!(result.conceded, !result.won);
                    assert!(result.won || !result.schneider || contract.schneider);
                    assert!(result.bock_trigger.is_none() || result.kontra > 1);
                }
            }
            // In every other game the declarer throws its points away.
            let cards = session.view().legal.cards;
            let worst = cards.iter().filter_map(|&c| Card::from_index(c));
            match worst.max_by_key(|c| c.augen()) {
                Some(card) if game % 2 == 0 && session.view().declarer == Some(0) => {
                    session.act(Action::Play(card)).unwrap();
                }
                _ => step(&mut session, &players),
            }
        }
        session.next_deal();
    }
    assert!(later[0] > 0 && later[1] > 0 && won > 0, "{later:?} {won}");
}

#[test]
fn a_gift_counts_as_high_as_it_was_sure() {
    let players = players();
    for seed in 40..60 {
        let mut session = Session::new(config(Mode::Classic, Level::Rookie), seed);
        until_offer(&mut session, &players, false, 0);
        if session.view().contract.unwrap().game == "null" || session.view().hand.len() < 10 {
            continue;
        }
        let value = |stage| {
            let mut given = session.clone();
            given.concede(&answer(&[], Some(1), stage)).unwrap();
            let result = given.view().result.unwrap();
            (result.won, result.value, result.base.unwrap())
        };
        let (won, plain, base) = value(Stage::Plain);
        let schneider = value(Stage::Schneider);
        let schwarz = value(Stage::Schwarz);
        assert!(won && schneider.0 && schwarz.0);
        assert!(plain >= session.view().bid, "a present covers the bid");
        assert!(schneider.1 == plain + base || plain > base * 2);
        assert_eq!(schwarz.1, schneider.1.max(plain) + base);
        return;
    }
    panic!("no fitting game");
}

/// Plays until the computer players offer the human the game.
fn until_gift(session: &mut Session, players: &Players) -> (usize, Stage) {
    for _ in 0..200 {
        while session.current().is_some() {
            if let Some(offer) = players.offer(session) {
                return offer;
            }
            step(session, players);
        }
        session.next_deal();
    }
    panic!("no offer");
}

#[test]
fn the_opponents_offer_only_lost_games() {
    let players = players();
    for (mode, games, least) in [(Mode::Classic, 120, 8), (Mode::God, 14, 1)] {
        let mut session = Session::new(config(mode, Level::Rookie), 12);
        let (mut offers, mut wrong) = (0, 0);
        for _ in 0..games {
            let mut offered = false;
            while session.current().is_some() {
                offered = offered || players.offer(&session).is_some();
                step(&mut session, &players);
            }
            offers += u32::from(offered);
            wrong += u32::from(offered && !session.result().unwrap().won);
            session.next_deal();
        }
        println!("{mode:?}: {offers} offers, {wrong} wrong");
        assert!(offers >= least, "{mode:?}: only {offers} offers");
        assert!(wrong * 10 <= offers, "{mode:?}: {wrong} of {offers}");
    }
}

#[test]
fn the_human_takes_an_offered_game() {
    let players = players();
    let mut session = Session::new(config(Mode::Classic, Level::Rookie), 1);
    let (first, stage) = until_gift(&mut session, &players);
    let text = serde_json::to_string(&(first, stage)).unwrap();
    let events = session.act_text(&format!("offer:{text}")).unwrap();
    let kinds: Vec<_> = events.iter().map(|e| (e.kind, e.player)).collect();
    assert_eq!(kinds, [("offer", Some(first)), ("agree", Some(3 - first))]);
    // The offer stays until it is answered, also after a restart.
    let mut copy = Session::restore(&session.save()).unwrap();
    for s in [&mut session, &mut copy] {
        let view = s.view();
        assert_eq!((view.phase, view.current), ("play", Some(0)));
        assert!(view.legal.offer && !view.legal.concede && view.legal.cards.is_empty());
        assert!(s.act(human_card(s)).is_err() && players.decide(s).is_none());
        assert!(players.offer(s).is_none() && players.answer(s).is_none());
        s.act_text("accept").unwrap();
        let view = s.view();
        let result = view.result.as_ref().unwrap();
        assert!(result.won && result.conceded && view.phase == "finished");
        assert_eq!(s.records().last().unwrap().declarer, Some(0));
        assert!(s.records().last().unwrap().points[0] > 50);
        assert!(s.act_text("accept").is_err());
        let again = Session::restore(&s.save()).unwrap().view();
        assert_eq!(again.result, view.result);
        assert!(s.next_deal() && !s.has_offer() && !s.is_gift());
    }
}

#[test]
fn a_declined_offer_does_not_come_back() {
    let players = players();
    let mut session = Session::new(config(Mode::Classic, Level::Rookie), 1);
    let (first, stage) = until_gift(&mut session, &players);
    let number = session.number();
    let current = session.current();
    session.offer(first, stage).unwrap();
    assert!(session.act_text("decline").unwrap().is_empty());
    assert_eq!(session.current(), current);
    session = Session::restore(&session.save()).unwrap();
    while session.current().is_some() {
        assert!(players.offer(&session).is_none());
        step(&mut session, &players);
    }
    assert_eq!(session.number(), number);
    assert!(!session.view().result.unwrap().conceded);
}

#[test]
fn a_save_with_an_impossible_offer_is_refused() {
    let players = players();
    let restores = |session: &Session, offer: serde_json::Value| {
        let mut save: serde_json::Value = serde_json::from_str(&session.save()).unwrap();
        save["offer"] = offer;
        Session::restore(&save.to_string()).is_some()
    };
    let mut session = Session::new(config(Mode::Classic, Level::Rookie), 1);
    until_gift(&mut session, &players);
    assert!(restores(&session, "declined".into()));
    assert!(restores(&session, serde_json::json!({"open": "plain"})));
    assert!(!restores(&session, "accepted".into()), "without an end");

    let mut session = Session::new(config(Mode::Classic, Level::Rookie), 1);
    until_offer(&mut session, &players, false, 1);
    assert!(restores(&session, serde_json::Value::Null));
    assert!(
        !restores(&session, serde_json::json!({"open": "plain"})),
        "to a defender"
    );
}
