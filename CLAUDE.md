# CLAUDE.md

A guide to this repository for coding agents and people. README.md says what the app does; this file
says how the code is laid out and what to watch for when changing it.

## What this is

MathSprint, an Android math game for K–6 and older players. It is ad-free, offline and English-only,
and it asks for no permissions: no ads, billing, analytics or tracking SDKs, no network, no external
links or chat on any screen. Keep it that way. Diamonds are earned by play and only buy cosmetics and
hints; never lock math behind them.

## Commands

```console
./gradlew :domain:test                 # plain JVM, about 10 s once warm
./gradlew :app:testDebugUnitTest       # Robolectric: data layer, text resources, screenshot tour (a few minutes)
./gradlew :app:testDebugUnitTest --tests '*ScreenshotTest.homeAndMenus'
./gradlew :app:lintDebug :app:assembleDebug
python3 tools/gen_text_keys.py         # after editing strings_domain.xml
python3 tools/make_sounds.py           # regenerates res/raw/sfx_*.wav
```

JDK 21 and Android platform 37 are needed. CI (`.github/workflows/ci.yml`) runs the tests, lint and
a debug build, and uploads the screenshots and the APK. For a published release, its `publish` job
also builds a signed release APK from the tag and attaches it to the release. The build reads the
version from `-PversionName` and `-PversionCode`, and signs a release build only when the
`MATHSPRINT_KEYSTORE` environment variable and its three companions are set (README.md, "Releases").

## Where things are

```
domain/        pure Kotlin, no Android: the rules of the game
  generator/   one generator per topic, distractors (near misses), AnswerChecker
  session/     GameSessionEngine: one game's score, streak, diamonds and summary
  practice/    mastery and the adaptive question source
  solver/      ExpressionParser and MathSolver, the step-by-step homework helper
  puzzle/      the 11 brain puzzles; each level comes from a fixed seed (PuzzleType.randomFor)
  multiplayer/ the online match protocol and LoopbackMultiplayerRepository (Robo, on the device)
  gamification/ diamonds, stars, streaks, badges, themes, avatars
  usecase/     RecordSession, RecordPuzzle, RecordDuel, DailyChallenge, CheckAchievements; Clock
  text/        TextKey (generated) and UiText
app/
  data/        Room (db/), DataStore settings, repositories, SoundPool and TextToSpeech
  di/          Hilt modules; @ApplicationScope is the scope for saves that must outlive a screen
  ui/          one package per screen; MathSprintRoot.kt holds the NavHost; navigation/Routes.kt
  ui/text/     UiText → string resources (TextKeyResources.kt is generated)
tools/         gen_text_keys.py, make_sounds.py
```

## How to

- **Add text the domain produces.** Add a `tk_<name>` string to `app/src/main/res/values/strings_domain.xml`
  with numbered placeholders (`%1$s`), run `python3 tools/gen_text_keys.py`, then use
  `UiText.of(TextKey.NAME, args…)`. `TextResourcesTest` runs the generators, solver and puzzles and
  fails if a text's argument count differs from its placeholders.
- **Add UI text.** Put it in `strings.xml`; no literals in composables except numbers, math symbols
  and emoji.
- **Add a screen.** A `@Serializable` route in `Routes.kt`, a `composable<Route>` in
  `MathSprintRoot.kt` with `dropUnlessResumed` around back, and a `@HiltViewModel` that reads its
  route with `savedStateHandle.toRoute<…>()`. Add it to the tour in `ScreenshotTest`.
- **Save a result.** Launch the save in the injected `@ApplicationScope` scope, not
  `viewModelScope`, so leaving the results screen at once doesn't cancel it.
- **Change the database.** Bump the version in `MathSprintDatabase`, add a migration, and commit
  the new schema JSON that KSP writes to `app/schemas`.

## Conventions

- Clean architecture: `domain` knows nothing of Android; view models expose `StateFlow` state and a
  `SharedFlow` of events; composables take state and lambdas.
- Touch targets are at least 56 dp (`MinTouch`). Timers never cut off an answer being typed.
- Kotlin official style. A KDoc says what a class or function is for; comments are rare.
- US English in the app's copy (it is read aloud with `Locale.US`).

## Traps

- AGP 9 has Kotlin built in: there is no `kotlin-android` plugin, and `kotlin.compose` and
  `kotlin.serialization` are applied alongside it. Kotlin 2.5.0 broke Hilt's code generation here;
  stay on 2.4.x until a Hilt release says otherwise.
- `getString` with fewer arguments than placeholders throws at run time. Every domain string uses
  `%n$s`, and the resource test checks counts.
- The game screen's timer bar redraws every frame, so under Compose tests the clock never idles. The
  screenshot tour calls `manualClock()` before such screens and moves time with `idle(ms)`.
- Robolectric runs coroutine delays on the main looper; `ScreenTour.idle(ms)` advances both it and
  the Compose clock. Room and DataStore answer on real threads, so wait for text with `await`.
- The manifest handles orientation and size changes itself (`configChanges`), so state survives
  rotation without recreating the activity; view models still own all game state.
- Room flows start empty: give a `StateFlow` a "not loaded" value (null) rather than a real-looking
  default, or the screen flashes the wrong thing (the daily challenge once showed "done").
