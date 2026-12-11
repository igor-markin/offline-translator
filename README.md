# Tirgum: a translator for Forkgram

A small Android app that translates Forkgram messages from Hebrew and English to Russian offline. It uses Firefox's
translation engine, Mozilla's models and a dictionary of fixes. No network, no cloud and no AI models.

Forkgram translates messages through the Offline Translator app (F-Droid, `dev.davidv.translator`): it binds to that
app's `dev.davidv.translator.ITranslationService`. This app answers at the same address with the same interface (the
AIDL files come from Offline Translator, MIT licence). So it is installed **instead of** Offline Translator, and nothing
changes in Forkgram: Settings → Language → Translation Engine → Offline Translator.

Everything else from Offline Translator is left out: text recognition in images, speech, documents, word dictionaries,
the browser and 60 languages. The code is written from scratch; only the service interface comes from Offline Translator.

## What is inside

| Part | What | Source |
|---|---|---|
| Engine | Firefox Translations, `mozilla/translations` inference v0.6.0 (commit `69c16b73`) | the same as in Hebrew Live |
| Hebrew → English | 1.0 tiny, 22.6 MB (3.0 in Mozilla's new registry, same files). Mozilla has no other Hebrew models | Mozilla's CDN, SHA-256 checked |
| English → Russian | 3.0 base, 46.7 MB: the Firefox desktop build, larger and better than the 3.1 mobile one | Mozilla's CDN, SHA-256 checked |
| Hebrew → English, big (optional) | OPUS-MT transformer-big, Helsinki-NLP, 2022-03-13, CC-BY 4.0; 239 MB, converted for the engine (vocabulary 60,272, intgemm8, no shortlist) | release `models-v3-heen-big` in igor-markin/tirgum-models, SHA-256 checked |
| Dictionary of fixes | built-in fixes (Shabak, "to oust", names) and your own list in the app | `Glossary.kt` |
| Shared dictionary | terms shared with Hebrew Live and Tirgum for Chrome (prefix letters, Russian case after a preposition); copied from `igor-markin/tirgum-core`, update with `scripts/update-core.sh`, check with `scripts/check-core.sh` | `SharedTerms.kt`, `app/src/main/assets/tirgum-core/` |

Hebrew goes through English, as in Firefox: Mozilla trains pairs only with English. These are two separate engine calls,
and the dictionary works at each step. The English is usually right ("the Shin Bet"), but the second model spoils it
(«Шин-беру», «ШАШиной»). So the built-in fixes replace the English with a form the second model translates well
("Shabak" → «Шабака»), expand abbreviations with a dot ("Maj. Gen.", "U.S.": the second model cuts the sentence at the
dot), and then fix the Russian.

## The big Hebrew model

A switch on the screen: «Иврит → английский: большая модель OPUS-MT» (Hebrew → English: big OPUS-MT model). On the news
of 07.12 it fixed what Mozilla's small model broke in headlines and rare words ("escaped a gesture", "Brewers'
protests", "was reversed"), but it is 14 times larger and much slower (about 20 times on one thread on a computer). Off
by default: the small one is used. How it was converted for the engine is in `heen-opus-big-NOTICE.txt` in the release.

## Cores

The Firefox engine multiplies matrices with the ruy library on one thread: it created a new ruy context for every
multiplication, and a default context uses one core. The patch `scripts/patches/ruy-threads.patch` (applied by
`fetch-deps.sh`) keeps one context per thread and gives it as many cores as chosen on the screen: 1, 2, 4 or 6, 4 by
default. 1 is the engine as in Firefox. The «Проверить скорость» (check speed) button translates a sample news item on
each number of cores and shows the time, and the journal shows how many cores each translation ran on.

Without a phone, the same can be measured on a Mac with Apple silicon, where the engine also multiplies through ruy:

```sh
scripts/speed/run.sh DIR_WITH_THE_BIG_MODEL path/to/hebrew-text.txt 1 2 4 6
```

## Journal

The last 200 translations for Forkgram: the Hebrew, the English between the models (shows which model made the
mistake), the translation, which Hebrew model translated it and whether the answer came from the cache. Since 1.0.8 also
"queue N ms" (how long the message waited while the engine was busy) and "load N ms" (the models were loaded again, for
example after Android unloaded the app). Since 1.0.10 a repeat that waited for the same text in the engine says "ждал такой же перевод"
(waited for the same translation) instead of "из кэша", and the first translation after a pause says "простой N мин" (idle
for N minutes).

## Queue

Forkgram asks to translate all messages on the screen at once (journal of 08.12: 8 messages in one second, the last one
ready after 16 s); Tirgum translates them one at a time. Several messages in one batch to the engine were tried on 08.12
on a Mac (big model, 29 messages): not faster (35.8 s against 35.1 s), and a different translation in 26 of 29, sometimes
bypassing the dictionary. So one at a time.

Since 1.0.10 the order is not arrival order (journal of 1.0.9: in a burst of 10 new messages the last one waited 14 s for
0.4 s of work). A message Forkgram asks for again while it waits goes first (it is on the screen now; the latest such
request first), then the shortest. A request for a text that is already waiting or being translated joins it and gets the
same answer.

## Dictionary of fixes

The app screen has a «Словарь правок» (dictionary of fixes) field. One line is one fix: `what => into what`.

- Russian on the left: a fix of the finished translation. `Гоффман => Гофман`.
- Hebrew on the left: these words go to the translator as a number mark it does not touch, and the mark becomes the
  Russian text on the right. `המבחן הוא מבחן המעשה => проверка — только делом`. If the mark is lost, the piece is
  translated again without it.
- `en:` at the start: a fix of the English between the two models (Hebrew goes through English); Russian on the right,
  also as a mark. `en: Bat Yam => Бат-Ям`. A mark does not decline and can move the words around it, so it suits words
  that do not decline.
- `/…/` on the left: a regular expression, `$1` on the right is its first group. `/Шин Бет(а)?/ => ШАБАК$1`.
- Only whole words match. Lines starting with `#` are skipped.

Your own fixes are applied first, then the built-in ones.

## How a message is translated

A message is cut into lines. Links, `t.me/…`, `@names`, emails and list markers stay as they are. A short heading before a
colon ("דיווח: …") is translated as a piece of its own: otherwise the second model loses it. The language of each piece is
detected by its letters: Hebrew goes through English, English goes directly, Russian is left alone. All pieces of one
message go to the engine in one batch.

## Build

```sh
scripts/fetch-deps.sh                      # engine sources into third_party/
./gradlew testDebugUnitTest assembleRelease
```

Requires Android SDK 36, NDK 28.2.13676358 and CMake 3.31.6. The APK is signed with the debug key
(`~/.android/debug.keystore`). arm64 only.

A check on the real engine without a phone:

```sh
scripts/host_jni.sh /tmp/hostjni
./gradlew testDebugUnitTest --tests '*HostTranslateTest' -Phost.lib=/tmp/hostjni \
  -Phost.models=<dir with heen/ and enru/> -Phost.texts=<dir with the news texts>
```

The news texts of this test are posts of a third-party Telegram channel, so they are not kept in the repository; without
`-Phost.texts` the test is skipped. It runs with `LD_PRELOAD=libjsig.so` from the JDK (on a Mac
`DYLD_INSERT_LIBRARIES=libjsig.dylib`): the engine installs its own signal handlers over Java's.

Model folders: Mozilla's models have one `vocab.spm`; OPUS-MT big (the `heenbig` pack) has `src.spm` and `trg.spm`,
and the engine tells them apart by `src.spm`. If a folder holds the big model under other names (`srcvocab.spm`,
`trgvocab.spm`), link them: `ln -s srcvocab.spm src.spm; ln -s trgvocab.spm trg.spm`.

On a Mac (Apple silicon) the same two scripts work from a plain checkout: `scripts/cmake-bin.sh` takes the newest CMake of the
Android SDK (`~/Library/Android/sdk/cmake/*/bin`, 3.22+ is needed; override with `CMAKE=`), `JAVA_HOME` must point to a
JDK, and `scripts/host-mac.cmake` (shared by `scripts/host-jni` and `scripts/speed`) sets what the engine needs there:
ruy instead of Accelerate, the ARM definitions, and two workarounds for the macOS 27 SDK (`-Dfdopen=fdopen` for zlib,
`-Wno-error=vla-cxx-extension`).

## Installing instead of Offline Translator

This app has its own signature, so it does not install over Offline Translator. Uninstall Offline Translator first (its
downloaded models are deleted with it), then install this APK and download the models on its screen (69 MB).

## Licences

Own code: MPL-2.0. Engine: MPL-2.0 (Mozilla), its libraries under MIT, Apache-2.0 and BSD. AIDL files: GPL-3.0-or-later
or MIT (MIT is used here), © 2025 dic1911. Mozilla's models are downloaded from Mozilla's server on first launch and are
not in the APK.
