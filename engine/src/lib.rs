// SPDX-License-Identifier: EUPL-1.2

//! Game sessions of Grand-Skat: series, scoring variants, Bock rounds and the
//! computer players. Rules, search and the neural card play come from the
//! Grand-Coach crates; this crate never explains or advises.
//!
//! The app talks to it through strings ([`wire`] actions, JSON views), see
//! `AGENTS.md`.

pub mod ai;
#[cfg(target_os = "android")]
mod android;
pub mod concede;
pub mod mephisto;
pub mod scoring;
pub mod session;
pub mod view;
pub mod wire;

pub use ai::{Players, Work};
pub use concede::Answer;
pub use session::{Config, Level, Mode, Scoring, Session};
