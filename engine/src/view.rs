// SPDX-License-Identifier: EUPL-1.2

//! What the app may show: plain data by player (0 human, 1 left, 2 right),
//! serialised to camelCase JSON. Hidden cards are never part of it.

use serde::Serialize;
use skat_core::{Action, Call, CardSet, Contract, KontraLevel, Phase, Seat, ValueLevel};

use crate::scoring::{bock_trigger, player_of, seat_of};
use crate::session::{Config, HUMAN, Mode, Session};
use crate::wire;

/// A card on the table and who played it.
#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct Played {
    /// Player.
    pub player: usize,
    /// Card index.
    pub card: u8,
}

/// The announced game.
#[derive(Clone, Debug, PartialEq, Eq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct ContractView {
    /// [`wire::game_name`].
    pub game: &'static str,
    /// Played without the Skat.
    pub hand: bool,
    /// Schneider announced.
    pub schneider: bool,
    /// Schwarz announced.
    pub schwarz: bool,
    /// Ouvert.
    pub ouvert: bool,
}

impl From<Contract> for ContractView {
    fn from(c: Contract) -> ContractView {
        ContractView {
            game: wire::game_name(c.game),
            hand: c.hand,
            schneider: c.schneider,
            schwarz: c.schwarz,
            ouvert: c.ouvert,
        }
    }
}

/// What the human may do now; all empty while a computer player is to move.
#[derive(Clone, Debug, Default, PartialEq, Eq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct Legal {
    /// Playable cards.
    pub cards: Vec<u8>,
    /// The next bid value to say.
    pub bid: Option<u16>,
    /// The value to hold.
    pub hold: Option<u16>,
    /// Passing is possible.
    pub pass: bool,
    /// Hand or pick up the Skat.
    pub skat: bool,
    /// Two cards are to be put away.
    pub discard: bool,
    /// Announcements in text form, e.g. `announce:grand:s`.
    pub announce: Vec<String>,
    /// Kontra may be said (besides playing a card).
    pub kontra: bool,
    /// Kontra must be answered yes or no before an Ouvert game.
    pub kontra_question: bool,
    /// Re must be answered yes or no.
    pub re_question: bool,
    /// The human may offer to give up the game.
    pub concede: bool,
    /// The opponents offer the game; to be answered yes or no.
    pub offer: bool,
}

/// A step of the multiplier and the count it reached.
#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize)]
pub struct Step {
    /// `game`, `hand`, `schneider`, `schneiderAnnounced`, `schwarz`,
    /// `schwarzAnnounced` or `ouvert`.
    pub level: &'static str,
    /// Multiplier so far.
    pub count: u8,
}

/// The settled game.
#[derive(Clone, Debug, PartialEq, Eq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct ResultView {
    /// Won by the declarer.
    pub won: bool,
    /// The value did not reach the bid.
    pub overbid: bool,
    /// Decided by giving up; `augen` mean nothing then.
    pub conceded: bool,
    /// Card points of the declarer with the Skat.
    pub augen: u8,
    /// Schneider counted.
    pub schneider: bool,
    /// Schwarz counted.
    pub schwarz: bool,
    /// Matadors: with (`true`) or without; `None` for Null.
    pub with: Option<bool>,
    /// Number of matadors.
    pub matadors: u8,
    /// Steps of the multiplier after the matadors; empty for Null.
    pub steps: Vec<Step>,
    /// Base value; `None` for Null.
    pub base: Option<u16>,
    /// Game value.
    pub value: u16,
    /// Value written down before doubling (higher when overbid).
    pub scored: u16,
    /// Kontra factor 1, 2 or 4.
    pub kontra: u32,
    /// Counted double as a Bock game.
    pub bock: bool,
    /// Why Bock games follow: `split`, `kontra`, `re`, `grandHand`.
    pub bock_trigger: Option<&'static str>,
}

/// Everything on the table.
#[derive(Clone, Debug, PartialEq, Eq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct TableView {
    /// Changes with every action and deal.
    pub version: u32,
    /// Options of the series.
    pub config: Config,
    /// Game number from 1.
    pub number: u32,
    /// `bidding`, `skat`, `discard`, `announce`, `play`, `finished` or
    /// `passedOut`.
    pub phase: &'static str,
    /// The series is over.
    pub over: bool,
    /// Dealing player.
    pub dealer: usize,
    /// Player to move.
    pub current: Option<usize>,
    /// Own cards (twelve before putting two away).
    pub hand: Vec<u8>,
    /// Possible actions of the human.
    pub legal: Legal,
    /// Cards held by each player.
    pub hand_sizes: [u8; 3],
    /// Current or final bid.
    pub bid: u16,
    /// Last call of each player during bidding: value, 0 for a pass.
    pub calls: [Option<u16>; 3],
    /// Declarer once bidding is over.
    pub declarer: Option<usize>,
    /// Hand game chosen (`true`) or Skat picked up (`false`).
    pub hand_game: Option<bool>,
    /// The announced game.
    pub contract: Option<ContractView>,
    /// Kontra factor so far: 1, 2 or 4.
    pub kontra: u32,
    /// Who said Kontra.
    pub kontra_by: Option<usize>,
    /// Trick in progress.
    pub trick: Vec<Played>,
    /// Last finished trick.
    pub last_trick: Vec<Played>,
    /// Winner of the last trick.
    pub last_winner: Option<usize>,
    /// Tricks won by each player.
    pub tricks: [u8; 3],
    /// Open cards of each player; `None` if hidden from the human.
    pub open: [Option<Vec<u8>>; 3],
    /// The Skat if the human may see it.
    pub skat: Option<Vec<u8>>,
    /// The settled game once it is over.
    pub result: Option<ResultView>,
    /// Totals per player.
    pub totals: [i32; 3],
    /// The current game counts double.
    pub bock: bool,
    /// Bock games still to play, the current one included.
    pub bock_left: u32,
}

fn cards(set: CardSet) -> Vec<u8> {
    set.iter().map(|c| c.index()).collect()
}

fn level_name(level: ValueLevel) -> &'static str {
    match level {
        ValueLevel::Spiel => "game",
        ValueLevel::Hand => "hand",
        ValueLevel::Schneider => "schneider",
        ValueLevel::SchneiderAngesagt => "schneiderAnnounced",
        ValueLevel::Schwarz => "schwarz",
        ValueLevel::SchwarzAngesagt => "schwarzAnnounced",
        ValueLevel::Ouvert => "ouvert",
    }
}

fn legal(actions: &[Action], bid: u16) -> Legal {
    let mut legal = Legal::default();
    for &action in actions {
        match action {
            Action::Play(card) => legal.cards.push(card.index()),
            Action::Bid(value) => legal.bid = Some(legal.bid.map_or(value, |b| b.min(value))),
            Action::Hold => legal.hold = Some(bid),
            Action::Pass => legal.pass = true,
            Action::Hand | Action::TakeSkat => legal.skat = true,
            Action::Discard(_) => legal.discard = true,
            Action::Announce(_) => legal.announce.push(wire::encode(action)),
            Action::Kontra => legal.kontra = true,
            Action::KeinKontra => legal.kontra_question = true,
            Action::Re | Action::KeinRe => legal.re_question = true,
        }
    }
    legal
}

impl Session {
    /// The table as the human sees it.
    pub fn view(&self) -> TableView {
        let dealer = self.dealer();
        let game = self.game();
        let own = game.view(seat_of(HUMAN, dealer));
        let all = game.omniscient_view();
        let god = self.config().mode == Mode::God;
        let conceded = self.is_conceded();
        let over = conceded || matches!(game.phase(), Phase::Beendet | Phase::Eingepasst);
        let mut legal = match conceded {
            true => Legal::default(),
            false => legal(&own.legal_actions, own.bid),
        };
        legal.concede = self.can_concede();
        legal.offer = self.has_offer();
        let by = |seat: Seat| player_of(seat, dealer);

        let mut calls = [None; 3];
        for record in &own.bidding {
            calls[by(record.seat)] = Some(match record.call {
                Call::Bid(v) | Call::Hold(v) => v,
                Call::Pass => 0,
            });
        }
        let mut tricks = [0; 3];
        for trick in &own.tricks {
            tricks[by(trick.winner)] += 1;
        }
        let leader = own.current_trick.leader.unwrap_or(Seat::Vorhand);
        let trick = own.current_trick.cards.iter().flatten().enumerate();
        let last = own.tricks.last();
        let open = std::array::from_fn(|player| {
            let seat = seat_of(player, dealer);
            let ouvert = own.declarer == Some(seat) && own.declarer_cards.is_some();
            (player == HUMAN || god || ouvert || over).then(|| cards(all.hands[seat.index()]))
        });
        // Dealt Skat or discard: known to the declarer who picked it up, to
        // everybody once the game is over.
        let skat = if over || god {
            Some(all.skat)
        } else {
            own.own_skat
        };
        let result = self.result().map(|r| {
            let calculation = r.calculation();
            let spitzen = calculation.as_ref().map(|c| c.spitzen);
            ResultView {
                won: r.won,
                overbid: r.ueberreizt,
                conceded: conceded && (self.is_gift() || r.won != (own.declarer == Some(own.seat))),
                augen: r.outcome.declarer_augen,
                schneider: r.schneider,
                schwarz: r.schwarz,
                with: spitzen.map(|s| s.mit),
                matadors: spitzen.map_or(0, |s| s.count),
                steps: calculation.as_ref().map_or_else(Vec::new, |c| {
                    c.steps
                        .iter()
                        .map(|&(l, count)| Step {
                            level: level_name(l),
                            count,
                        })
                        .collect()
                }),
                base: calculation.as_ref().map(|c| c.base),
                value: r.game_value,
                scored: r.scored_value,
                kontra: r.outcome.kontra.factor() as u32,
                bock: self.is_bock(),
                bock_trigger: bock_trigger(&r).filter(|_| self.config().bock),
            }
        });
        TableView {
            version: self.version(),
            config: *self.config(),
            number: self.number(),
            phase: match own.phase {
                _ if conceded => "finished",
                Phase::Reizen => "bidding",
                Phase::SkatAufnahme => "skat",
                Phase::Druecken => "discard",
                Phase::Ansage => "announce",
                Phase::Spiel => "play",
                Phase::Beendet => "finished",
                Phase::Eingepasst => "passedOut",
            },
            over: self.is_over(),
            dealer,
            current: self.current(),
            hand: cards(own.hand),
            legal,
            hand_sizes: std::array::from_fn(|p| own.hand_sizes[seat_of(p, dealer).index()]),
            bid: own.bid,
            calls,
            declarer: own.declarer.map(by),
            hand_game: own.hand_game,
            contract: own.contract.map(ContractView::from),
            kontra: own.kontra.factor() as u32,
            kontra_by: game
                .kontra_by()
                .filter(|_| own.kontra != KontraLevel::None)
                .map(by),
            trick: trick
                .map(|(i, c)| Played {
                    player: by(Seat::from_index(leader.index() + i)),
                    card: c.index(),
                })
                .collect(),
            last_trick: last.map_or_else(Vec::new, |t| {
                (0..3)
                    .map(|i| Played {
                        player: by(t.seat_of(i)),
                        card: t.cards[i].index(),
                    })
                    .collect()
            }),
            last_winner: last.map(|t| by(t.winner)),
            tricks,
            open,
            skat: skat.filter(|s| !s.is_empty()).map(cards),
            result,
            totals: self.totals(),
            bock: self.is_bock(),
            bock_left: self.bock_left(),
        }
    }
}
