# Contributing to Grand-Skat

Thank you for helping! Bug reports, ideas, translations, drawings and code are all welcome.
You can write in English or German; code, comments, commits and documentation are in English.

## Reporting a bug

Open an [issue](https://github.com/naturelle137/Grand-Skat/issues/new/choose) and tell us what you
did, what happened and what you expected. Your device, the Android version, the app version and the
kind of table (Classic, Mephisto or God Mode) help a lot, and so does a screenshot. If you think a
rule is wrong, please write down the bids, the announced game and the score.

Ideas go the same way. For anything bigger than a small fix, please open an issue before you start,
so that we can agree on the direction first.

## Setting up

You need:

- **Linux or macOS**; on Windows, build inside WSL, because a shell script builds the engine
- **JDK 21**
- **Android SDK** with platform 37.2, build tools 36.0.0 and NDK 28.2.13676358. In Android Studio
  use the SDK Manager, on the command line:

  ```sh
  sdkmanager "platform-tools" "platforms;android-37.2" "build-tools;36.0.0" "ndk;28.2.13676358"
  ```

- **Rust** 1.95 or newer. With [rustup](https://rustup.rs) there is nothing else to do: it reads
  `engine/rust-toolchain.toml` and fetches the right version and the Android targets. Without
  rustup, install the targets `aarch64-linux-android`, `armv7-linux-androideabi` and
  `x86_64-linux-android` yourself.
- **Python 3** for the licence notices.

Tell Gradle where the SDK is, either with the variable `ANDROID_HOME` or with a file
`local.properties` in the project folder:

```properties
sdk.dir=/path/to/Android/Sdk
```

## Building and testing

```sh
./gradlew :app:assembleDebug                         # the app, for phones, tablets and emulators
./gradlew :app:assembleDebug -Pgrandskat.abis=x86_64 # faster: emulator only; arm64-v8a on Apple silicon
./gradlew :app:installDebug                          # build and install on a connected device
```

Gradle builds the Rust engine by itself. The first build takes a while, later ones are quick.

Please run the checks for the part you changed before you open a pull request:

```sh
# engine
cd engine
cargo fmt
cargo clippy --profile fast --all-targets -- -D warnings
cargo test --profile fast

# app, from the project folder
./gradlew :app:testDebugUnitTest :app:lintRelease :app:assembleDebug
```

If you changed dependencies, run `scripts/notices.py` as well and commit the files it updates.

## Where things are

| Folder | Content |
|---|---|
| `app/` | the Android app: Kotlin and Jetpack Compose |
| `app/src/main/assets/` | finished pictures, cards, sounds, voices and the model for the computer players |
| `engine/` | the Rust engine: series, scoring, computer players; `android.rs` is the bridge to Kotlin |
| `art/` | sources of the graphics, sounds and voices, and the scripts that turn them into assets |
| `docs/` | origin and licences of everything we did not make ourselves |
| `scripts/` | tools for the repository |

The rules of Skat, the search and the neural network come from
[Grand-Coach](https://github.com/naturelle137/grand-coach). A mistake in the rules is usually fixed
there; if you are not sure, just report it here.

## Pull requests

- Create a branch from `main` and keep each pull request to one topic.
- Say what changes and why, and link the issue if there is one.
- Add a test when you fix a bug or change how the engine plays or scores.
- Add a screenshot when you change something visible. Check it on a narrow phone and on a tablet.
- Put texts into the string resources, in German and in English.
- The check `ci-ok` must be green before we merge.

Commits and pull request titles follow [Conventional Commits](https://www.conventionalcommits.org/):
`type(scope): description`, with the types `feat`, `fix`, `docs`, `style`, `refactor`, `perf`,
`test` and `chore`. The scope is optional. Examples:

```text
feat(app): show the last trick on a long press
fix(engine): count Schneider in a lost Grand Hand
```

## Licences

By contributing you agree that your code is licensed under the [EUPL-1.2](LICENSE) and your
graphics, sounds, texts and other content under [CC BY-SA 4.0](LICENSE-ASSETS). You keep your copyright.
Please start new code files with `SPDX-License-Identifier: EUPL-1.2` in a comment, and only
contribute what you made yourself or what one of the licences below allows. Tell us if a picture or a
voice was made with a generator, and with which one. Never imitate the voice of a real person.

### Allowed third-party licences

List third-party code, libraries, fonts, graphics and sounds in [docs/third-party.md](docs/third-party.md)
before you add them. These licences are fine (`scripts/notices.py` reads the first list):

- **Code and libraries**: `EUPL-1.2`, `MIT`, `MIT-0`, `Apache-2.0`,
  `Apache-2.0 WITH LLVM-exception`, `BSD-2-Clause`, `BSD-3-Clause`, `ISC`, `Zlib`, `BSL-1.0`,
  `Unicode-3.0`, `Unicode-DFS-2016`, `Unlicense`, `0BSD`, `CC0-1.0`, `MPL-2.0`
- **Fonts**: `OFL-1.1`, `Bitstream-Vera`, `Ubuntu-font-1.0` (unchanged only) and the licences for
  code
- **Graphics, sounds, texts**: public domain, `CC-PDM-1.0`, `CC0-1.0`, `CC-BY-3.0`, `CC-BY-4.0`, `CC-BY-SA-4.0`
  and the permissive licences for code
- **Tools** that only run during development and are never shipped: any OSI-approved licence

With `A OR B` one of the two must be allowed, with `A AND B` both. Changed MPL files stay under the
MPL. Not allowed are GPL, AGPL or LGPL without an allowed alternative, source-available licences
such as SSPL or BUSL, NC and ND licences, and files of unclear origin. Please ask in an issue if
yours is not listed.
