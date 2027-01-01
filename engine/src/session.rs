// SPDX-License-Identifier: EUPL-1.2

//! A series of games: one human (player 0) and two computer players (1 left,
//! 2 right), dealt clockwise. Pure state; the computer's decisions come from
//! [`crate::Players`].

use serde::{Deserialize, Serialize};
use skat_core::{Action, Event, Game, GameResult, Phase, RuleConfig};

use crate::concede::{self, Answer, Stage};
use crate::scoring::{BOCK_ROUND, bock_trigger, player_of, points, seat_of};
use crate::wire;

/// The human player.
pub const HUMAN: usize = 0;
/// Version of the save format.
const SAVE_VERSION: u32 = 1;

/// Table mode.
#[derive(Clone, Copy, Debug, PartialEq, Eq, Hash, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum Mode {
    /// Fair opponents of one [`Level`].
    Classic,
    /// The computer players know every card.
    Mephisto,
    /// Everybody knows every card.
    God,
}

/// Strength of both computer players at a Classic table.
#[derive(Clone, Copy, Debug, PartialEq, Eq, Hash, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum Level {
    /// Grünschnabel.
    Rookie,
    /// Leicht.
    Easy,
    /// Mittel.
    Medium,
    /// Schwer.
    Strong,
}

/// How games are written down.
#[derive(Clone, Copy, Debug, PartialEq, Eq, Hash, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum Scoring {
    /// Tournament scoring.
    SeegerFabian,
    /// Kneipenskat: the declarer's game points only.
    Pub,
}

/// Everything chosen before a series.
#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Config {
    /// Table mode.
    pub mode: Mode,
    /// Strength; ignored outside [`Mode::Classic`].
    pub level: Level,
    /// Scoring system.
    pub scoring: Scoring,
    /// Kontra and Re allowed.
    pub kontra: bool,
    /// Bock rounds.
    pub bock: bool,
    /// Games in the series; 0 plays on until the player stops.
    pub games: u32,
}

/// One line of the score sheet.
#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Record {
    /// Game number from 1.
    pub number: u32,
    /// Declaring player; `None` if everybody passed.
    pub declarer: Option<usize>,
    /// Game name ([`wire::game_name`]); empty if everybody passed.
    pub game: String,
    /// Played without the Skat.
    pub hand: bool,
    /// Ouvert.
    pub ouvert: bool,
    /// Won by the declarer.
    pub won: bool,
    /// Kontra factor: 1, 2 or 4.
    pub kontra: u32,
    /// A Bock game.
    pub bock: bool,
    /// Points of this game per player.
    pub points: [i32; 3],
    /// Totals after this game per player.
    pub totals: [i32; 3],
}

/// Something that happened, for the table animation.
#[derive(Clone, Debug, PartialEq, Eq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct TableEvent {
    /// Kind: `bid`, `hold`, `pass`, `won`, `passedOut`, `hand`, `take`,
    /// `discard`, `announce`, `kontra`, `noKontra`, `re`, `noRe`, `reveal`,
    /// `card`, `trick`, `concede`, `agree`, `refuse` or `finish`.
    pub kind: &'static str,
    /// Acting player (for `trick` its winner).
    pub player: Option<usize>,
    /// Bid value.
    pub value: u16,
    /// Cards of a `card` or `trick`, in play order.
    pub cards: Vec<u8>,
}

/// A running series.
#[derive(Clone, Debug)]
pub struct Session {
    config: Config,
    seed: u64,
    number: u32,
    game: Game,
    history: Vec<Action>,
    records: Vec<Record>,
    /// Games of Bock rounds still to play, the current one included.
    bock_left: u32,
    /// The human gave the current game up, and how high it counts.
    conceded: Option<Stage>,
    /// Trick in which the others last refused that.
    refused: Option<usize>,
    version: u32,
}

#[derive(Serialize, Deserialize)]
struct Save {
    save: u32,
    config: Config,
    seed: u64,
    number: u32,
    records: Vec<Record>,
    bock_left: u32,
    history: Vec<String>,
    #[serde(default)]
    conceded: Option<Stage>,
    #[serde(default)]
    refused: Option<usize>,
}

/// SplitMix64 step; separates the streams derived from one series seed.
pub(crate) fn mix(hash: u64, value: u64) -> u64 {
    let mut z = hash ^ value.wrapping_add(0x9E37_79B9_7F4A_7C15);
    z = (z ^ (z >> 30)).wrapping_mul(0xBF58_476D_1CE4_E5B9);
    z = (z ^ (z >> 27)).wrapping_mul(0x94D0_49BB_1331_11EB);
    z ^ (z >> 31)
}

/// Seed of the deal of game `number` in the series `seed`.
pub fn deal_seed(seed: u64, number: u32) -> u64 {
    mix(mix(seed, 1), u64::from(number))
}

/// Player who deals game `number` in the series `seed`.
pub fn dealer_of(seed: u64, number: u32) -> usize {
    ((mix(seed, 2) % 3 + u64::from(number)) % 3) as usize
}

fn deal(config: &Config, seed: u64, number: u32) -> Game {
    let rules = RuleConfig {
        kontra_re: config.kontra,
    };
    Game::new(deal_seed(seed, number), rules)
}

impl Session {
    /// A new series. The same `seed` always gives the same deals.
    pub fn new(config: Config, seed: u64) -> Session {
        Session {
            config,
            seed,
            number: 1,
            game: deal(&config, seed, 1),
            history: Vec::new(),
            records: Vec::new(),
            bock_left: 0,
            conceded: None,
            refused: None,
            version: 0,
        }
    }

    /// The chosen options.
    pub fn config(&self) -> &Config {
        &self.config
    }

    /// Series seed.
    pub fn seed(&self) -> u64 {
        self.seed
    }

    /// Number of the current game, from 1.
    pub fn number(&self) -> u32 {
        self.number
    }

    /// The current game.
    pub fn game(&self) -> &Game {
        &self.game
    }

    /// Seed of the current deal, which also identifies it.
    pub fn deal_id(&self) -> u64 {
        deal_seed(self.seed, self.number)
    }

    /// The dealing player.
    pub fn dealer(&self) -> usize {
        dealer_of(self.seed, self.number)
    }

    /// Changes with every action and deal.
    pub fn version(&self) -> u32 {
        self.version
    }

    /// Finished games.
    pub fn records(&self) -> &[Record] {
        &self.records
    }

    /// Totals per player.
    pub fn totals(&self) -> [i32; 3] {
        self.records.last().map_or([0; 3], |r| r.totals)
    }

    /// Bock games still to play; after a finished game without the current.
    pub fn bock_left(&self) -> u32 {
        self.bock_left
    }

    /// Whether the current game counts double.
    pub fn is_bock(&self) -> bool {
        match self.finished_record() {
            Some(record) => record.bock,
            None => self.bock_left > 0,
        }
    }

    /// Player whose turn it is.
    pub fn current(&self) -> Option<usize> {
        if self.conceded.is_some() {
            return None;
        }
        let dealer = self.dealer();
        self.game.current_seat().map(|s| player_of(s, dealer))
    }

    /// The settled game, played out or given up.
    pub fn result(&self) -> Option<GameResult> {
        match self.conceded {
            Some(stage) => concede::result(&self.game, seat_of(HUMAN, self.dealer()), stage),
            None => self.game.result().copied(),
        }
    }

    /// The human gave up the current game.
    pub fn is_conceded(&self) -> bool {
        self.conceded.is_some()
    }

    /// The human may offer to give up: on turn in card play with a choice
    /// left, and once per trick.
    pub fn can_concede(&self) -> bool {
        let question = |a: &Action| matches!(a, Action::KeinKontra | Action::Re | Action::KeinRe);
        self.current() == Some(HUMAN)
            && self.game.phase() == Phase::Spiel
            && self.game.tricks().len() < 9
            && self.refused != Some(self.game.tricks().len())
            && !self.game.legal_actions().iter().any(question)
    }

    /// The human gives up; `answer` is what [`crate::Players::answer`] said.
    pub fn concede(&mut self, answer: &Answer) -> Result<Vec<TableEvent>, String> {
        if !self.can_concede() {
            return Err("giving up is not possible now".into());
        }
        let said = |kind, player| TableEvent {
            kind,
            player,
            value: 0,
            cards: vec![],
        };
        let mut events = vec![said("concede", Some(HUMAN))];
        events.extend(answer.refused.iter().map(|&p| said("refuse", Some(p))));
        events.extend(answer.agreed.map(|p| said("agree", Some(p))));
        self.version += 1;
        if answer.accepted() {
            self.conceded = Some(answer.stage);
            self.settle();
            events.push(said("finish", None));
        } else {
            self.refused = Some(self.game.tricks().len());
        }
        Ok(events)
    }

    /// The record of the current game once it is over.
    pub fn finished_record(&self) -> Option<&Record> {
        self.records.last().filter(|r| r.number == self.number)
    }

    /// `true` once the last game of the series is over.
    pub fn is_over(&self) -> bool {
        self.config.games > 0
            && self.finished_record().is_some()
            && self.number >= self.config.games
    }

    /// Applies an action of the player to move.
    pub fn act(&mut self, action: Action) -> Result<Vec<TableEvent>, String> {
        if self.conceded.is_some() {
            return Err("the game was given up".into());
        }
        let events = self.game.apply(action).map_err(|e| format!("{e:?}"))?;
        self.history.push(action);
        self.version += 1;
        if matches!(self.game.phase(), Phase::Beendet | Phase::Eingepasst) {
            self.settle();
        }
        let dealer = self.dealer();
        Ok(events.iter().map(|e| table_event(e, dealer)).collect())
    }

    /// [`Session::act`] for the text form, or [`Session::concede`] for an
    /// answer as `concede:` and JSON.
    pub fn act_text(&mut self, action: &str) -> Result<Vec<TableEvent>, String> {
        if let Some(answer) = action.strip_prefix("concede:") {
            return self.concede(&serde_json::from_str(answer).map_err(|e| e.to_string())?);
        }
        let action = wire::decode(action).ok_or_else(|| format!("malformed action {action}"))?;
        self.act(action)
    }

    fn settle(&mut self) {
        let dealer = self.dealer();
        let bock = self.bock_left > 0;
        let before = self.totals();
        let record = match self.result() {
            Some(result) => {
                let by_seat = points(&result, self.config.scoring, bock);
                let mut by_player = [0; 3];
                for seat in skat_core::Seat::ALL {
                    by_player[player_of(seat, dealer)] = by_seat[seat.index()];
                }
                self.after_bock(&result);
                let contract = result.outcome.contract;
                Record {
                    number: self.number,
                    declarer: Some(player_of(result.outcome.declarer, dealer)),
                    game: wire::game_name(contract.game).into(),
                    hand: contract.hand,
                    ouvert: contract.ouvert,
                    won: result.won,
                    kontra: result.outcome.kontra.factor() as u32,
                    bock,
                    points: by_player,
                    totals: [0; 3],
                }
            }
            // Everybody passed: a line without points. It uses up no Bock game.
            None => Record {
                number: self.number,
                declarer: None,
                game: String::new(),
                hand: false,
                ouvert: false,
                won: false,
                kontra: 1,
                bock: false,
                points: [0; 3],
                totals: [0; 3],
            },
        };
        let totals = std::array::from_fn(|i| before[i] + record.points[i]);
        self.records.push(Record { totals, ..record });
    }

    fn after_bock(&mut self, result: &GameResult) {
        self.bock_left = self.bock_left.saturating_sub(1);
        if self.config.bock && bock_trigger(result).is_some() {
            self.bock_left += BOCK_ROUND;
        }
    }

    /// Deals the next game; `false` while the current one is unfinished or
    /// after the last one.
    pub fn next_deal(&mut self) -> bool {
        if self.finished_record().is_none() || self.is_over() {
            return false;
        }
        self.number += 1;
        self.game = deal(&self.config, self.seed, self.number);
        self.conceded = None;
        self.refused = None;
        self.history.clear();
        self.version += 1;
        true
    }

    /// The series as text, to continue it later.
    pub fn save(&self) -> String {
        let save = Save {
            save: SAVE_VERSION,
            config: self.config,
            seed: self.seed,
            number: self.number,
            records: self.records.clone(),
            bock_left: self.bock_left,
            history: self.history.iter().map(|&a| wire::encode(a)).collect(),
            conceded: self.conceded,
            refused: self.refused,
        };
        serde_json::to_string(&save).expect("a session is plain data")
    }

    /// A saved series, rebuilt by replaying the current game; `None` if the
    /// text is damaged or from an unknown version.
    pub fn restore(text: &str) -> Option<Session> {
        let save: Save = serde_json::from_str(text).ok()?;
        if save.save != SAVE_VERSION || save.number == 0 {
            return None;
        }
        let mut game = deal(&save.config, save.seed, save.number);
        let mut history = Vec::with_capacity(save.history.len());
        for text in &save.history {
            let action = wire::decode(text)?;
            game.apply(action).ok()?;
            history.push(action);
        }
        if save.conceded.is_some() && game.phase() != Phase::Spiel {
            return None;
        }
        let over =
            save.conceded.is_some() || matches!(game.phase(), Phase::Beendet | Phase::Eingepasst);
        let settled = save.records.last().is_some_and(|r| r.number == save.number);
        let finished = save.records.len() as u32;
        if over != settled || finished != save.number - u32::from(!settled) {
            return None;
        }
        Some(Session {
            config: save.config,
            seed: save.seed,
            number: save.number,
            game,
            history,
            records: save.records,
            bock_left: save.bock_left,
            conceded: save.conceded,
            refused: save.refused,
            version: 0,
        })
    }
}

fn table_event(event: &Event, dealer: usize) -> TableEvent {
    let make = |kind, seat: Option<skat_core::Seat>, value, cards| TableEvent {
        kind,
        player: seat.map(|s| player_of(s, dealer)),
        value,
        cards,
    };
    match *event {
        Event::Bid { seat, value } => make("bid", Some(seat), value, vec![]),
        Event::Held { seat, value } => make("hold", Some(seat), value, vec![]),
        Event::Passed { seat } => make("pass", Some(seat), 0, vec![]),
        Event::BiddingWon { declarer, bid } => make("won", Some(declarer), bid, vec![]),
        Event::Eingepasst => make("passedOut", None, 0, vec![]),
        Event::HandChosen { declarer } => make("hand", Some(declarer), 0, vec![]),
        Event::SkatTaken { declarer } => make("take", Some(declarer), 0, vec![]),
        Event::Discarded { declarer } => make("discard", Some(declarer), 0, vec![]),
        Event::Announced { declarer, .. } => make("announce", Some(declarer), 0, vec![]),
        Event::Kontra { seat } => make("kontra", Some(seat), 0, vec![]),
        Event::KeinKontra { seat } => make("noKontra", Some(seat), 0, vec![]),
        Event::Re { seat } => make("re", Some(seat), 0, vec![]),
        Event::KeinRe { seat } => make("noRe", Some(seat), 0, vec![]),
        Event::Revealed { declarer, .. } => make("reveal", Some(declarer), 0, vec![]),
        Event::CardPlayed { seat, card } => make("card", Some(seat), 0, vec![card.index()]),
        Event::TrickWon { trick } => {
            let cards = trick.cards.iter().map(|c| c.index()).collect();
            make("trick", Some(trick.winner), 0, cards)
        }
        Event::GameFinished { .. } => make("finish", None, 0, vec![]),
    }
}
