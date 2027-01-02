# AGENTS.md

Android Skat game. No coaching in the game; the only teaching is the optional tutorial.
README.md and CONTRIBUTING.md are written for humans (README: German and English in one file).
All other docs: English, for agents, current state only, no more than necessary.

## Fixed decisions
- One difficulty for both opponents. Modes: Classic (Greenhorn, Easy, Medium, Hard), Mephisto, God
  Mode. Never show algorithm names (Monte Carlo, network, hybrid) in the UI.
- Never tell the player how Mephisto works: not in the app, not in README or release notes.
- Greenhorn, Easy: Grand-Coach classic AI. Medium, Hard: Grand-Coach card-play network.
- Defaults: German, French four-colour deck, Seeger-Fabian, Kontra/Re on, Bock off, sound on.
- Sound: cards, shuffling, a double knock for "pass", a quiet room only at the table. The room never
  plays over or stops the music of another app (`Room` in `Sounds.kt`); the short samples may play over
  it. No VIBRATE permission (`ui/Haptics.kt`).
- Calls: German in both languages. Gerda: old, deep, smoky, cheeky, Westphalian. Hinnerk: gruff, drawling,
  Hamburg, trilled r, "Jou". The human (woman or man): Frankfurt, German r. All say "Grang". Bids as at a
  real table: "Zwo", "Null" for 23; a hold is never a plain "Ja". Made-up voices only, never an imitation of a real person.
- Remarks (`game/Remarks.kt`): after about every third game Gerda or Hinnerk says something short; never during
  a game, never advice. A line must be true in every case of its topic, whoever lost; no names, no gender of the
  human, friendly. Words with translation: `remarks` in `art/voices/lines.json`.
- Giving up (`engine/src/concede.rs`) follows ISkO 4.4.1 to 4.4.3. The button is always there on the
  human's turn; never show it, or hint, because a game is lost.
  Opponents offer the human declarer the game once, only if both see no chance; one alone stays silent. Who answers uses only what their seat
  may know.
- Reference device: Galaxy Tab A 2016 (SM-T580): Android 8.1, 32-bit ARM, 8 × Cortex-A53, 2 GB,
  1920 × 1200. Every change must stay fluid there. The network is only
  for the update check (`Updates.kt`); the game must work without it.

## Structure
- `engine/`: Rust, owns rules, series, scoring, saved state and opponents. Kotlin sends action
  strings and renders the JSON view (`src/view.rs` ↔ `engine/Model.kt`).
- Contract: `engine/tests/contract.rs` writes `app/src/test/resources/engine.txt`, read by
  `ModelTest.kt`. After a format change: `UPDATE_FIXTURES=1 cargo test --profile fast --test contract`.
- Grand-Coach crates are pinned by revision in `engine/Cargo.toml`. Rule errors are fixed there.
- Opponents think ahead (`Players::prepare`); live waits are bounded in `src/ai.rs`. Keep both.
- Pictures and sounds in `app/src/main/assets` are generated: `art/cards.py`, `art/scene.py`,
  `art/sounds.py`, `art/voices.py`. Edit `art/`, run the script, commit both. After a change of `art/voices/lines.json`
  run `say`, `listen`, `pick`, `cut` for that voice. The takes (RAW) are not in git: without them everything is said again. Hands of the figures: four fingers each,
  thumbs behind the cards.

## Traps
- No mipmaps on HARDWARE bitmaps: the renderer of Android 8 aborts.
- Room loops: `MediaPlayer` has a gap at each turn and `MediaCodec` needs 5 s for a minute of Vorbis on
  the SM-T580, so they are ADPCM in a static `AudioTrack`. `SoundPool` cuts samples at 1 MB of PCM;
  its `play` blocks for some milliseconds.
- To record what the app plays: emulator with `QEMU_AUDIO_DRV=wav QEMU_WAV_PATH=…`.
- `engine/tests/games.rs` guards that prepared and live opponents decide alike; no wall clock in
  decisions other than the bounded waits.
- Texts exist twice: `values/` (German) and `values-en/`.

## Checks
Commands: CONTRIBUTING.md. UI changes: look at tablet (1920 × 1200, 240 dpi, API 27) and phone.
Dependencies: `scripts/notices.py`. New files from others: `docs/third-party.md` first.

## Release
1. `versionCode`, `versionName` in `app/build.gradle.kts`.
2. Signing key: properties file named by `GRANDSKAT_SIGNING_PROPERTIES` (default
   `~/Android/keystores/grand-skat.properties`), never in git. Always the same key.
3. Smoke test on API 27. The release APK is ARM only; for an x86_64 emulator build it with
   `-Pgrandskat.abis=x86_64` first. Then, last and without that property:
   `./gradlew :app:lintRelease :app:assembleRelease`; the APK must hold `lib/arm64-v8a` and
   `lib/armeabi-v7a`.
4. Tag `vX.Y.Z`, GitHub release with `Grand-Skat-X.Y.Z.apk` and its SHA-256, notes German first.
   Installed apps find updates by this tag and the `.apk` asset; pre-releases count, drafts do not.
