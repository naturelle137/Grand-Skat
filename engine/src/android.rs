// SPDX-License-Identifier: EUPL-1.2

//! JNI functions of the Kotlin object `engine.NativeEngine`. Sessions are
//! handed out as numbers of a registry, never as pointers, so a late call for
//! a released session is harmless. Panics become `null`, 0 or `false`.

use std::collections::HashMap;
use std::panic::{AssertUnwindSafe, catch_unwind};
use std::sync::atomic::{AtomicI64, Ordering};
use std::sync::{Arc, LazyLock, Mutex, OnceLock};

use jni::JNIEnv;
use jni::objects::{JByteArray, JClass, JString};
use jni::sys::{jboolean, jint, jlong, jstring};
use serde::Serialize;

use crate::ai::{Players, Work};
use crate::session::{Config, Session, TableEvent};
use crate::wire;

type Shared = Arc<Mutex<Session>>;

static PLAYERS: OnceLock<Players> = OnceLock::new();
static SESSIONS: LazyLock<Mutex<HashMap<i64, Shared>>> = LazyLock::new(Mutex::default);
static NEXT: AtomicI64 = AtomicI64::new(1);

#[derive(Serialize)]
struct Outcome {
    events: Vec<TableEvent>,
    error: Option<String>,
}

fn guarded<T>(fallback: T, body: impl FnOnce() -> Option<T>) -> T {
    catch_unwind(AssertUnwindSafe(body))
        .ok()
        .flatten()
        .unwrap_or(fallback)
}

fn with<T>(id: jlong, body: impl FnOnce(&mut Session) -> T) -> Option<T> {
    let shared = SESSIONS
        .lock()
        .unwrap_or_else(|e| e.into_inner())
        .get(&id)?
        .clone();
    let mut session = shared.lock().unwrap_or_else(|e| e.into_inner());
    Some(body(&mut session))
}

fn register(session: Session) -> jlong {
    let id = NEXT.fetch_add(1, Ordering::Relaxed);
    SESSIONS
        .lock()
        .unwrap_or_else(|e| e.into_inner())
        .insert(id, Arc::new(Mutex::new(session)));
    id
}

fn text(env: &mut JNIEnv, value: &JString) -> Option<String> {
    env.get_string(value).ok().map(Into::into)
}

fn reply(env: &JNIEnv, value: Option<String>) -> jstring {
    value
        .and_then(|v| env.new_string(v).ok())
        .map_or(std::ptr::null_mut(), |s| s.into_raw())
}

fn hash(hex: &str) -> Option<[u8; 32]> {
    let mut out = [0; 32];
    if hex.len() != 64 {
        return None;
    }
    for (i, byte) in out.iter_mut().enumerate() {
        *byte = u8::from_str_radix(hex.get(2 * i..2 * i + 2)?, 16).ok()?;
    }
    Some(out)
}

/// `load(model: ByteArray, sha256: String): Boolean` – `true` if the neural
/// model is usable. Later calls keep the first result.
#[unsafe(no_mangle)]
pub extern "system" fn Java_io_github_naturelle137_grandskat_engine_NativeEngine_load(
    mut env: JNIEnv,
    _: JClass,
    model: JByteArray,
    sha256: JString,
) -> jboolean {
    guarded(0, || {
        let expected = hash(&text(&mut env, &sha256)?)?;
        let bytes = env.convert_byte_array(&model).ok()?;
        Some(u8::from(
            PLAYERS
                .get_or_init(|| Players::new(&bytes, &expected))
                .has_model(),
        ))
    })
}

/// `create(config: String, seed: Long): Long` – 0 for a malformed config.
#[unsafe(no_mangle)]
pub extern "system" fn Java_io_github_naturelle137_grandskat_engine_NativeEngine_create(
    mut env: JNIEnv,
    _: JClass,
    config: JString,
    seed: jlong,
) -> jlong {
    guarded(0, || {
        let config: Config = serde_json::from_str(&text(&mut env, &config)?).ok()?;
        Some(register(Session::new(config, seed as u64)))
    })
}

/// `restore(save: String): Long` – 0 if the text is unusable.
#[unsafe(no_mangle)]
pub extern "system" fn Java_io_github_naturelle137_grandskat_engine_NativeEngine_restore(
    mut env: JNIEnv,
    _: JClass,
    save: JString,
) -> jlong {
    guarded(0, || {
        Some(register(Session::restore(&text(&mut env, &save)?)?))
    })
}

/// `release(session: Long)`.
#[unsafe(no_mangle)]
pub extern "system" fn Java_io_github_naturelle137_grandskat_engine_NativeEngine_release(
    _: JNIEnv,
    _: JClass,
    session: jlong,
) {
    SESSIONS
        .lock()
        .unwrap_or_else(|e| e.into_inner())
        .remove(&session);
}

/// `save(session: Long): String?`.
#[unsafe(no_mangle)]
pub extern "system" fn Java_io_github_naturelle137_grandskat_engine_NativeEngine_save(
    env: JNIEnv,
    _: JClass,
    session: jlong,
) -> jstring {
    reply(&env, guarded(None, || Some(with(session, |s| s.save()))))
}

/// `view(session: Long): String?` – [`crate::view::TableView`] as JSON.
#[unsafe(no_mangle)]
pub extern "system" fn Java_io_github_naturelle137_grandskat_engine_NativeEngine_view(
    env: JNIEnv,
    _: JClass,
    session: jlong,
) -> jstring {
    let json = guarded(None, || {
        Some(with(session, |s| serde_json::to_string(&s.view()).ok()).flatten())
    });
    reply(&env, json)
}

/// `records(session: Long): String?` – every [`crate::session::Record`].
#[unsafe(no_mangle)]
pub extern "system" fn Java_io_github_naturelle137_grandskat_engine_NativeEngine_records(
    env: JNIEnv,
    _: JClass,
    session: jlong,
) -> jstring {
    let json = guarded(None, || {
        Some(with(session, |s| serde_json::to_string(s.records()).ok()).flatten())
    });
    reply(&env, json)
}

/// `act(session: Long, action: String): String?` – `{"events":[…],"error":null}`.
#[unsafe(no_mangle)]
pub extern "system" fn Java_io_github_naturelle137_grandskat_engine_NativeEngine_act(
    mut env: JNIEnv,
    _: JClass,
    session: jlong,
    action: JString,
) -> jstring {
    let json = guarded(None, || {
        let action = text(&mut env, &action)?;
        let outcome = match with(session, |s| s.act_text(&action))? {
            Ok(events) => Outcome {
                events,
                error: None,
            },
            Err(error) => Outcome {
                events: Vec::new(),
                error: Some(error),
            },
        };
        Some(serde_json::to_string(&outcome).ok())
    });
    reply(&env, json)
}

/// `nextDeal(session: Long): Boolean`.
#[unsafe(no_mangle)]
pub extern "system" fn Java_io_github_naturelle137_grandskat_engine_NativeEngine_nextDeal(
    _: JNIEnv,
    _: JClass,
    session: jlong,
) -> jboolean {
    guarded(0, || with(session, |s| u8::from(s.next_deal())))
}

/// `decide(session: Long): String?` – the computer player's action or an
/// offer to give up, `null` if the human is to move. Blocks; the session stays usable meanwhile.
#[unsafe(no_mangle)]
pub extern "system" fn Java_io_github_naturelle137_grandskat_engine_NativeEngine_decide(
    env: JNIEnv,
    _: JClass,
    session: jlong,
) -> jstring {
    let action = guarded(None, || {
        let snapshot = with(session, |s| s.clone())?;
        let players = PLAYERS.get()?;
        if let Some(offer) = players.offer(&snapshot) {
            let offer = serde_json::to_string(&offer).ok()?;
            return Some(Some(format!("offer:{offer}")));
        }
        Some(players.decide(&snapshot).map(wire::encode))
    });
    reply(&env, action)
}

/// `answer(session: Long): String?` – what the computer players say to giving
/// up, as an action for `act`; `null` if that is not possible. Blocks like
/// `decide`.
#[unsafe(no_mangle)]
pub extern "system" fn Java_io_github_naturelle137_grandskat_engine_NativeEngine_answer(
    env: JNIEnv,
    _: JClass,
    session: jlong,
) -> jstring {
    let action = guarded(None, || {
        let snapshot = with(session, |s| s.clone())?;
        let answer = PLAYERS.get()?.answer(&snapshot)?;
        Some(
            serde_json::to_string(&answer)
                .ok()
                .map(|a| format!("concede:{a}")),
        )
    });
    reply(&env, action)
}

/// `work(session: Long, ahead: Int): String?` – what [`Work`] the auction of
/// the current deal (0) or the next one (1) is. Equal texts are equal work.
#[unsafe(no_mangle)]
pub extern "system" fn Java_io_github_naturelle137_grandskat_engine_NativeEngine_work(
    env: JNIEnv,
    _: JClass,
    session: jlong,
    ahead: jint,
) -> jstring {
    let json = guarded(None, || {
        let work = with(session, |s| Work::of(s, ahead.unsigned_abs()))?;
        Some(serde_json::to_string(&work).ok())
    });
    reply(&env, json)
}

/// `prepare(work: String)` – works ahead; call it on a low-priority thread.
#[unsafe(no_mangle)]
pub extern "system" fn Java_io_github_naturelle137_grandskat_engine_NativeEngine_prepare(
    mut env: JNIEnv,
    _: JClass,
    work: JString,
) {
    guarded((), || {
        let work: Work = serde_json::from_str(&text(&mut env, &work)?).ok()?;
        PLAYERS.get()?.prepare(&work);
        Some(())
    });
}

/// `stop()` – ends a running `prepare`.
#[unsafe(no_mangle)]
pub extern "system" fn Java_io_github_naturelle137_grandskat_engine_NativeEngine_stop(
    _: JNIEnv,
    _: JClass,
) {
    if let Some(players) = PLAYERS.get() {
        players.stop();
    }
}
