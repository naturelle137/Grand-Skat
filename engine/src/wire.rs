// SPDX-License-Identifier: EUPL-1.2

//! Text form of actions between app and engine, e.g. `bid:20`,
//! `discard:3,17`, `announce:grand:hsz` or `play:12`. Cards are their
//! `skat-core` index (`suit * 8 + rank`).

use skat_core::{Action, Announcement, Card, CardSet, GameType, Suit};

/// Name of a game type in views and actions.
pub fn game_name(game: GameType) -> &'static str {
    match game {
        GameType::Farbe(Suit::Kreuz) => "clubs",
        GameType::Farbe(Suit::Pik) => "spades",
        GameType::Farbe(Suit::Herz) => "hearts",
        GameType::Farbe(Suit::Karo) => "diamonds",
        GameType::Grand => "grand",
        GameType::Null => "null",
    }
}

/// Inverse of [`game_name`].
pub fn parse_game(name: &str) -> Option<GameType> {
    Some(match name {
        "clubs" => GameType::Farbe(Suit::Kreuz),
        "spades" => GameType::Farbe(Suit::Pik),
        "hearts" => GameType::Farbe(Suit::Herz),
        "diamonds" => GameType::Farbe(Suit::Karo),
        "grand" => GameType::Grand,
        "null" => GameType::Null,
        _ => return None,
    })
}

/// The text form of `action`. Announcement flags: `s` Schneider, `z`
/// Schwarz, `o` Ouvert.
pub fn encode(action: Action) -> String {
    match action {
        Action::Bid(v) => format!("bid:{v}"),
        Action::Hold => "hold".into(),
        Action::Pass => "pass".into(),
        Action::Hand => "hand".into(),
        Action::TakeSkat => "take".into(),
        Action::Discard(cards) => {
            let ids: Vec<String> = cards.iter().map(|c| c.index().to_string()).collect();
            format!("discard:{}", ids.join(","))
        }
        Action::Announce(a) => {
            let mut flags = String::new();
            for (on, flag) in [(a.schneider, 's'), (a.schwarz, 'z'), (a.ouvert, 'o')] {
                if on {
                    flags.push(flag);
                }
            }
            format!("announce:{}:{flags}", game_name(a.game))
        }
        Action::Play(card) => format!("play:{}", card.index()),
        Action::Kontra => "kontra".into(),
        Action::KeinKontra => "nokontra".into(),
        Action::Re => "re".into(),
        Action::KeinRe => "nore".into(),
    }
}

/// Inverse of [`encode`]; `None` for malformed text. Legality is checked by
/// the rule engine.
pub fn decode(text: &str) -> Option<Action> {
    let mut parts = text.split(':');
    let card = |s: &str| s.parse().ok().and_then(Card::from_index);
    let action = match parts.next()? {
        "bid" => Action::Bid(parts.next()?.parse().ok()?),
        "hold" => Action::Hold,
        "pass" => Action::Pass,
        "hand" => Action::Hand,
        "take" => Action::TakeSkat,
        "discard" => {
            let cards: Option<CardSet> = parts.next()?.split(',').map(card).collect();
            Action::Discard(cards?)
        }
        "announce" => {
            let game = parse_game(parts.next()?)?;
            let flags = parts.next().unwrap_or("");
            if flags.chars().any(|c| !"szo".contains(c)) {
                return None;
            }
            Action::Announce(Announcement {
                game,
                schneider: flags.contains('s'),
                schwarz: flags.contains('z'),
                ouvert: flags.contains('o'),
            })
        }
        "play" => Action::Play(card(parts.next()?)?),
        "kontra" => Action::Kontra,
        "nokontra" => Action::KeinKontra,
        "re" => Action::Re,
        "nore" => Action::KeinRe,
        _ => return None,
    };
    parts.next().is_none().then_some(action)
}

#[cfg(test)]
mod tests {
    use super::*;
    use skat_core::{Game, RuleConfig};

    #[test]
    fn every_legal_action_survives_the_round_trip() {
        for seed in 0..60 {
            let mut game = Game::new(seed, RuleConfig { kontra_re: true });
            let mut step = seed as usize;
            while !game.legal_actions().is_empty() {
                let legal = game.legal_actions();
                for &a in &legal {
                    assert_eq!(decode(&encode(a)), Some(a));
                }
                step = step * 31 + 7;
                game.apply(legal[step % legal.len()]).unwrap();
            }
        }
    }

    #[test]
    fn malformed_text_is_rejected() {
        for text in [
            "",
            "bid",
            "bid:x",
            "play:32",
            "discard:1,99",
            "announce:skat:",
            "announce:grand:q",
            "hold:1",
        ] {
            assert_eq!(decode(text), None, "{text}");
        }
    }
}
