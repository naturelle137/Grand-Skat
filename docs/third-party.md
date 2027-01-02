# Third-party files and libraries

Record a file or library here before it enters the repository. Allowed licences:
[CONTRIBUTING.md](../CONTRIBUTING.md#allowed-third-party-licences). Licence texts shipped with the
app: [THIRD-PARTY-NOTICES.txt](../app/src/main/assets/THIRD-PARTY-NOTICES.txt).

## Files

| File | Source | Author | Licence | Changes |
|---|---|---|---|---|
| `app/src/main/assets/model/card-play.gcnn` | [Grand-Coach](https://github.com/naturelle137/grand-coach) `assets/models/card-play.gcnn`, revision in `engine/Cargo.toml` | naturelle137 and contributors | CC-BY-SA-4.0 | none |
| `art/backs/god.svg`, `art/backs/mephisto.svg` | Grand-Coach `assets/cards/*/back.svg` | naturelle137 and contributors | CC-BY-SA-4.0 | none; rendered to WebP for the app |
| Suit symbols in `art/cards.py` | Grand-Coach `tools/cardgen` | naturelle137 and contributors | CC-BY-SA-4.0 | shapes unchanged, some colours changed; rendered to WebP for the app |
| `art/sounds/card*.ogg` | [Casino Audio 1.0](https://kenney.nl/assets/casino-audio), copies from <https://github.com/cullumi/trinity> | Kenney Vleugels (Kenney) | CC0-1.0 | none; cut and filtered for the app, slaps mixed with the next |
| `art/sounds/impactWood_light_*.ogg` | [Impact Sounds 1.0](https://kenney.nl/assets/impact-sounds), copies from <https://github.com/DickyDicky7/TokenTale-The-Elemental-Saga> | Kenney Vleugels (Kenney) | CC0-1.0 | as above |
| `art/sounds/shuffle-256508.flac` | Freesound 256508 "Riffle Card Shuffle", from [FSD50K](https://zenodo.org/records/4060432) | Kodack | CC0-1.0 | cut; filtered for the app |
| `art/sounds/shuffle-423767.flac` | Freesound 423767 "Card shuffling", from FSD50K | SomeoneCool14 | CC0-1.0 | cut; filtered for the app |
| `art/sounds/knock-369710.flac` | Freesound 369710 "Wood Knock", from FSD50K | Mrguff | CC0-1.0 | cut; doubled for the app |
| `art/sounds/pub-aporee-70581.ogg` | radio aporee, [Volles Wirtshaus Frauenhofer](https://archive.org/details/aporee_61369_70581) | jakob.roth | CC-PDM-1.0 | 65 s from 5:19 on, mono; filtered, evened out and made a loop for the app |
| `art/sounds/fire-aporee-58876.ogg` | radio aporee, [Spadelsberg, fireplace](https://archive.org/details/aporee_51595_58876) | Hoerma | CC-PDM-1.0 | 65 s from 2:15 on, mono; as above, with a roar from `art/sounds.py` |
| `app/src/main/res/font/bitter.ttf` | <https://github.com/google/fonts/tree/main/ofl/bitter> | The Bitter Project Authors | OFL-1.1, reserved name "Bitter Pro" | none |
| `gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.jar` | <https://github.com/gradle/gradle> | Gradle, Inc. and contributors | Apache-2.0 | none; not in the APK |
| `scripts/licences/*.txt` | font, Kotlin and NDK distributions | see files | licence texts | none |

## Generated pictures and voices

| Files | Tool | Input | Changes |
|---|---|---|---|
| Scenes and opponents in `app/src/main/assets`, court figures in `art/courts` | FLUX.2 [klein] 4B, Black Forest Labs, run locally, weights Apache-2.0 (not distributed here) | text prompts; no third-party picture | cut out, retouched, scaled |
| `art/voices/*.flac`, `app/src/main/assets/voices` | [Qwen3-TTS-12Hz-1.7B](https://huggingface.co/Qwen/Qwen3-TTS-12Hz-1.7B-VoiceDesign) VoiceDesign and Base, Alibaba Cloud, run locally, weights Apache-2.0 (not distributed here) | descriptions of made-up people in `art/voices/lines.json`; no recording of a real person | cut, evened out |

## Libraries in the APK

All unchanged. Versions: `engine/Cargo.lock`, `gradle/libs.versions.toml`. Crates: normal
dependencies of the Android targets without procedural macros, which only run during the build.
Where a licence offers a choice: Apache-2.0, otherwise MIT. Grand-Coach crates are git dependencies.

After a dependency change run `scripts/notices.py`; it rewrites the tables below and the notices of
the app. A new Maven group must be added to `ANDROID` in the script.

<!-- written by scripts/notices.py: begin -->

### Android libraries (Maven groups)

| Name | Source | Author | Licence |
|---|---|---|---|
| androidx.activity, androidx.annotation, androidx.arch.core, androidx.autofill, androidx.collection, androidx.compose.animation, androidx.compose.foundation, androidx.compose.material, androidx.compose.material3, androidx.compose.runtime, androidx.compose.ui, androidx.concurrent, androidx.core, androidx.customview, androidx.emoji2, androidx.graphics, androidx.interpolator, androidx.lifecycle, androidx.navigationevent, androidx.profileinstaller, androidx.savedstate, androidx.startup, androidx.tracing, androidx.versionedparcelable, androidx.window | <https://github.com/androidx/androidx> | The Android Open Source Project | Apache-2.0 |
| com.google.guava | <https://github.com/google/guava> | The Guava Authors | Apache-2.0 |
| org.jetbrains | <https://github.com/JetBrains/java-annotations> | JetBrains s.r.o. | Apache-2.0 |
| org.jetbrains.kotlin | <https://github.com/JetBrains/kotlin> | 2010-2024 JetBrains s.r.o and respective authors and developers | Apache-2.0 |
| org.jetbrains.kotlinx | <https://github.com/Kotlin> | 2010-2024 JetBrains s.r.o and respective authors and developers | Apache-2.0 |
| org.jspecify | <https://github.com/jspecify/jspecify> | The JSpecify Authors | Apache-2.0 |

### Rust crates

| Name | Source | Author | Licence |
|---|---|---|---|
| `addr2line` | <https://github.com/gimli-rs/addr2line> | The gimli Developers | Apache-2.0 OR MIT |
| `adler2` | <https://github.com/oyvindln/adler2> | Jonas Schievink, oyvindln | 0BSD OR MIT OR Apache-2.0 |
| `ahash` | <https://github.com/tkaitchuck/ahash> | Tom Kaitchuck | MIT OR Apache-2.0 |
| `aho-corasick` | <https://github.com/BurntSushi/aho-corasick> | Andrew Gallant | Unlicense OR MIT |
| `allocator-api2` | <https://github.com/zakarumych/allocator-api2> | Zakarum | MIT OR Apache-2.0 |
| `async-channel` | <https://github.com/smol-rs/async-channel> | Stjepan Glavina | Apache-2.0 OR MIT |
| `backtrace` | <https://github.com/rust-lang/backtrace-rs> | The Rust Project Developers | MIT OR Apache-2.0 |
| `bitflags` | <https://github.com/bitflags/bitflags> | The Rust Project Developers | MIT OR Apache-2.0 |
| `block-buffer`, `cpufeatures` | <https://github.com/RustCrypto/utils> | RustCrypto Developers | MIT OR Apache-2.0 |
| `burn`, `burn-backend`, `burn-core`, `burn-dispatch`, `burn-einsum`, `burn-flex`, `burn-ir`, `burn-linalg`, `burn-nn`, `burn-pack`, `burn-std`, `burn-tensor` | <https://github.com/tracel-ai/burn> | Nathaniel Simard & Burn Framework Contributors, laggui, Dilshod Tadjibaev, nathanielsimard | MIT OR Apache-2.0 |
| `bytemuck` | <https://github.com/Lokathor/bytemuck> | Lokathor | Zlib OR Apache-2.0 OR MIT |
| `byteorder` | <https://github.com/BurntSushi/byteorder> | Andrew Gallant | Unlicense OR MIT |
| `bytes` | <https://github.com/tokio-rs/bytes> | Carl Lerche, Sean McArthur | MIT |
| `cesu8` | <https://github.com/emk/cesu8-rs> | Eric Kidd | Apache-2.0 OR MIT |
| `cfg-if` | <https://github.com/rust-lang/cfg-if> | Alex Crichton | MIT OR Apache-2.0 |
| `chacha20` | <https://github.com/RustCrypto/stream-ciphers> | RustCrypto Developers | MIT OR Apache-2.0 |
| `ciborium`, `ciborium-io`, `ciborium-ll` | <https://github.com/enarx/ciborium> | Nathaniel McCallum | Apache-2.0 |
| `colored` | <https://github.com/mackwic/colored> | Thomas Wickham | MPL-2.0 |
| `combine` | <https://github.com/Marwes/combine> | Markus Westerlind | MIT |
| `concurrent-queue` | <https://github.com/smol-rs/concurrent-queue> | Stjepan Glavina, Taiki Endo, John Nunley | Apache-2.0 OR MIT |
| `const-oid` | <https://github.com/RustCrypto/formats> | RustCrypto Developers | Apache-2.0 OR MIT |
| `crossbeam-utils` | <https://github.com/crossbeam-rs/crossbeam> | The Crossbeam Project Developers | MIT OR Apache-2.0 |
| `crypto-common`, `digest` | <https://github.com/RustCrypto/traits> | RustCrypto Developers | MIT OR Apache-2.0 |
| `cubecl-common`, `cubecl-environment` | <https://github.com/tracel-ai/cubecl> | Dilshod Tadjibaev, Nathaniel Simard | MIT OR Apache-2.0 |
| `cubecl-zspace` | <https://crates.io/crates/cubecl-zspace> | nathanielsimard, louisfd, maxtremblay, crutcher | MIT OR Apache-2.0 |
| `data-encoding` | <https://github.com/ia0/data-encoding> | Julien Cretin, Google Inc. | MIT |
| `derive_more` | <https://github.com/JelteF/derive_more> | Jelte Fennema | MIT |
| `dyn-stack` | <https://codeberg.org/sarah-quinones/dyn-stack> | sarah | MIT |
| `embassy-futures` | <https://github.com/embassy-rs/embassy> | project contributors | MIT OR Apache-2.0 |
| `enumset` | <https://github.com/Lymia/enumset> | Alissa Rao | MIT OR Apache-2.0 |
| `equivalent` | <https://github.com/indexmap-rs/equivalent> | project contributors | Apache-2.0 OR MIT |
| `etcetera` | <https://github.com/lunacookies/etcetera> | project contributors | MIT OR Apache-2.0 |
| `event-listener-strategy` | <https://github.com/smol-rs/event-listener-strategy> | John Nunley | Apache-2.0 OR MIT |
| `event-listener` | <https://github.com/smol-rs/event-listener> | Stjepan Glavina, John Nunley | Apache-2.0 OR MIT |
| `fastrand` | <https://github.com/smol-rs/fastrand> | Stjepan Glavina | Apache-2.0 OR MIT |
| `float8` | <https://github.com/EricLBuehler/float8> | Eric Buehler | MIT |
| `foldhash` | <https://github.com/orlp/foldhash> | Orson Peters | Zlib |
| `futures-core`, `futures-io` | <https://github.com/rust-lang/futures-rs> | Alex Crichton, The Tokio Authors | MIT OR Apache-2.0 |
| `futures-lite` | <https://github.com/smol-rs/futures-lite> | Stjepan Glavina, Contributors to futures-rs | Apache-2.0 OR MIT |
| `gemm`, `gemm-c32`, `gemm-c64`, `gemm-common`, `gemm-f16`, `gemm-f32`, `gemm-f64` | <https://github.com/sarah-ek/gemm> | sarah | MIT |
| `getrandom` | <https://github.com/rust-random/getrandom> | The Rand Project Developers | MIT OR Apache-2.0 |
| `gimli` | <https://github.com/gimli-rs/gimli> | The Rust Project Developers | MIT OR Apache-2.0 |
| `half` | <https://github.com/VoidStarKat/half-rs> | Kathryn Long | MIT OR Apache-2.0 |
| `hashbrown` | <https://github.com/rust-lang/hashbrown> | Amanieu d'Antras | MIT OR Apache-2.0 |
| `hybrid-array` | <https://github.com/RustCrypto/hybrid-array> | RustCrypto Developers | MIT OR Apache-2.0 |
| `itoa` | <https://github.com/dtolnay/itoa> | David Tolnay | MIT OR Apache-2.0 |
| `jni-sys` | <https://github.com/jni-rs/jni-sys> | Steven Fackler, Robert Bragg | MIT OR Apache-2.0 |
| `jni` | <https://github.com/jni-rs/jni-rs> | Josh Chase | MIT OR Apache-2.0 |
| `libc` | <https://github.com/rust-lang/libc> | The Rust Project Developers | MIT OR Apache-2.0 |
| `libm` | <https://github.com/rust-lang/compiler-builtins> | Alex Crichton, Amanieu d'Antras, Jorge Aparicio, Trevor Gross | MIT |
| `lock_api`, `parking_lot`, `parking_lot_core` | <https://github.com/Amanieu/parking_lot> | Amanieu d'Antras | MIT OR Apache-2.0 |
| `log` | <https://github.com/rust-lang/log> | The Rust Project Developers | MIT OR Apache-2.0 |
| `memchr` | <https://github.com/BurntSushi/memchr> | Andrew Gallant, bluss | Unlicense OR MIT |
| `miniz_oxide` | <https://github.com/Frommi/miniz_oxide> | Frommi, oyvindln, Rich Geldreich | MIT OR Zlib OR Apache-2.0 |
| `nom` | <https://github.com/rust-bakery/nom> | Geoffroy Couprie | MIT |
| `num-complex` | <https://github.com/rust-num/num-complex> | The Rust Project Developers | MIT OR Apache-2.0 |
| `num-traits` | <https://github.com/rust-num/num-traits> | The Rust Project Developers | MIT OR Apache-2.0 |
| `object` | <https://github.com/gimli-rs/object> | The Gimli Developers | Apache-2.0 OR MIT |
| `once_cell` | <https://github.com/matklad/once_cell> | Aleksey Kladov | MIT OR Apache-2.0 |
| `oneshot` | <https://github.com/faern/oneshot> | Linus Färnstrand | MIT OR Apache-2.0 |
| `parking` | <https://github.com/smol-rs/parking> | Stjepan Glavina, The Rust Project Developers | Apache-2.0 OR MIT |
| `pin-project-lite` | <https://github.com/taiki-e/pin-project-lite> | project contributors | Apache-2.0 OR MIT |
| `portable-atomic` | <https://github.com/taiki-e/portable-atomic> | project contributors | Apache-2.0 OR MIT |
| `ppv-lite86` | <https://github.com/cryptocorrosion/cryptocorrosion> | The CryptoCorrosion Contributors | MIT OR Apache-2.0 |
| `pulp`, `pulp-wasm-simd-flag` | <https://github.com/sarah-quinones/pulp> | sarah quiñones | MIT |
| `rand_chacha` | <https://github.com/rust-random/rngs> | The Rand Project Developers, The Rust Project Developers, The CryptoCorrosion Contributors | MIT OR Apache-2.0 |
| `rand_core` | <https://github.com/rust-random/rand_core> | The Rand Project Developers | MIT OR Apache-2.0 |
| `rand_distr` | <https://github.com/rust-random/rand_distr> | The Rand Project Developers | MIT OR Apache-2.0 |
| `rand` | <https://github.com/rust-random/rand> | The Rand Project Developers, The Rust Project Developers | MIT OR Apache-2.0 |
| `raw-cpuid` | <https://github.com/gz/rust-cpuid> | Gerd Zellweger | MIT |
| `reborrow` | <https://github.com/sarah-ek/reborrow> | sarah | MIT |
| `regex`, `regex-automata`, `regex-syntax` | <https://github.com/rust-lang/regex> | The Rust Project Developers, Andrew Gallant | MIT OR Apache-2.0 |
| `rustc-demangle` | <https://github.com/rust-lang/rustc-demangle> | Alex Crichton | MIT OR Apache-2.0 |
| `scopeguard` | <https://github.com/bluss/scopeguard> | bluss | MIT OR Apache-2.0 |
| `serde_bytes` | <https://github.com/serde-rs/bytes> | David Tolnay | MIT OR Apache-2.0 |
| `serde_json` | <https://github.com/serde-rs/json> | project contributors | MIT OR Apache-2.0 |
| `serde_spanned`, `toml`, `toml_datetime`, `toml_parser`, `toml_writer` | <https://github.com/toml-rs/toml> | Individual contributors | MIT OR Apache-2.0 |
| `serde`, `serde_core` | <https://github.com/serde-rs/serde> | Erick Tryzelaar, David Tolnay | MIT OR Apache-2.0 |
| `sha2` | <https://github.com/RustCrypto/hashes> | RustCrypto Developers | MIT OR Apache-2.0 |
| `skat-ai`, `skat-analysis`, `skat-core`, `skat-nn` | <https://github.com/naturelle137/grand-coach> | naturelle137 and contributors | EUPL-1.2 |
| `smallvec` | <https://github.com/smallvec/smallvec> | The Servo Project Developers | MIT OR Apache-2.0 |
| `spin` | <https://codeberg.org/zesterer/spin> | Mathijs van de Nes, John Ericson, Joshua Barretto | MIT |
| `thiserror` | <https://github.com/dtolnay/thiserror> | David Tolnay | MIT OR Apache-2.0 |
| `tynm` | <https://github.com/azriel91/tynm> | Azriel Hoh | MIT OR Apache-2.0 |
| `typenum` | <https://github.com/paholg/typenum> | Paho Lurie-Gregg | MIT OR Apache-2.0 |
| `uuid` | <https://github.com/uuid-rs/uuid> | The Rust Project Developers, Ashley Mannix, Christopher Armstrong, Dylan DPC, Hunar Roop Kahlon | Apache-2.0 OR MIT |
| `web-time` | <https://github.com/daxpedda/web-time> | dAxpeDDa | MIT OR Apache-2.0 |
| `winnow` | <https://github.com/winnow-rs/winnow> | project contributors | MIT |
| `zerocopy` | <https://github.com/google/zerocopy> | The Fuchsia Authors. | BSD-2-Clause OR Apache-2.0 OR MIT |
| `zmij` | <https://github.com/dtolnay/zmij> | David Tolnay | MIT |

### Parts of the compilers and of the libraries above

| Name | Source | Author | Licence |
|---|---|---|---|
| Rust standard library | <https://github.com/rust-lang/rust> | The Rust Project Developers | MIT OR Apache-2.0 |
| compiler_builtins (in the Rust standard library) | <https://github.com/rust-lang/compiler-builtins> | The compiler-builtins and LLVM contributors | MIT AND Apache-2.0 WITH LLVM-exception |
| libunwind (Android NDK) | <https://github.com/llvm/llvm-project> | The LLVM contributors | Apache-2.0 WITH LLVM-exception |
| Bionic start files (Android NDK) | <https://android.googlesource.com/platform/bionic> | The Android Open Source Project | BSD-2-Clause |
| GWT and Guava code (in kotlin-stdlib) | <https://github.com/JetBrains/kotlin/tree/master/license> | Google Inc., The Guava Authors | Apache-2.0 |
| Boost math functions (in kotlin-stdlib) | <https://www.boost.org> | Eric Ford & Hubert Holin | BSL-1.0 |
| ThreeTen backport (in kotlin-stdlib) | <https://github.com/ThreeTen/threetenbp> | Stephen Colebourne & Michael Nascimento Santos | BSD-3-Clause |

<!-- written by scripts/notices.py: end -->
