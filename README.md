# MathSprint

MathSprint is an Android math game for Kindergarten to Grade 6, and for teens and adults who want
to keep their mental math sharp. It covers counting, addition, subtraction, multiplication,
division, exponents and roots, and fractions, from first facts to multi-digit and decimal work.

It is free in every sense a family cares about:

- **No ads, no purchases.** There are no ad or billing SDKs, no paywalls, no subscriptions and no
  loot boxes. Diamonds are earned by playing and only buy looks (themes and animal avatars) and
  extra hints. No math is ever locked.
- **Nothing leaves the device.** The app asks for no permissions, not even internet access. There
  is no sign-in, no analytics and no tracking. A player is a first name or nickname and an animal.
  The app keeps its data out of Android's cloud backup and phone-to-phone transfer, so even that stays
  on the phone.
- **Offline.** Everything works in airplane mode, including the step-by-step homework helper.

## What's in it

| | |
|---|---|
| **Play** | Four tiers of six levels per topic, with stars. Half right passes a level; three stars needs 90 %. |
| **Learn** | Short lessons with pictures and spoken text, and flashcards with a memory trick on the back. |
| **Practice** | Endless questions that come back to the facts a player gets wrong or answers slowly. End it any time to save it and see how it went. |
| **Quiz** | 10, 15 or 20 multiple-choice questions and a score card with every answer to review. |
| **Test** | A test builder: pick topics, level, length and an optional time limit. No hints, no marks until the end. |
| **Daily challenge** | Ten mixed questions for the player's grade, once a day, for 25 bonus diamonds. |
| **Duel** | Two players on one device, face to face on a phone or side by side on a tablet. First to 5, 10 or 15, or a 60-second sprint, with an optional handicap. |
| **Online match** | A preview against Robo, a robot that plays on the device. Room codes, quick match, and what happens when a player drops out all work, but nothing goes over a network. |
| **Brain puzzles** | 11 games with 30 levels each: sliding tiles, Sudoku (4×4, 6×6, 9×9), missing operator, true or false, memory match, sequences, balance scale, target number, bubble pop, number pyramid and equation grid. |
| **Tables explorer** | The 12×12 (or 20×20) times table and division tables, with dot arrays and tricks. |
| **Homework helper** | Type a problem and get the working as a teacher would write it: columns with carrying and borrowing, long division, common denominators, order of operations, and one-variable equations such as `2x + 5 = 13`. |
| **Progress** | Problems solved, a 14-day activity chart, accuracy by topic, a times-table mastery map, recent games and 17 badges. |

Questions never repeat a fact twice in a row, division always comes out whole unless remainders are
on, beginner subtraction never goes below zero, and fraction answers must be in simplest form (in
Play, Practice and the daily challenge, a player who gives `2/4` is asked to simplify rather than
marked wrong). Wrong choices in multiple choice come from real mistakes: an off-by-one, a
neighboring table fact, a forgotten carry.

Timers are Relaxed (none), Normal (20 seconds a question) or Speed (8 seconds). A timer never cuts
a player off mid-answer: once they start typing, the answer is theirs to finish. The timer bar
goes from green through amber to red without flashing. Questions can be read aloud, sounds and
vibration can be turned off, and there is a high-contrast mode and three text sizes. Every touch
target is at least 56 dp.

## Building

You need JDK 21 and the Android SDK (platform 37). Point Gradle at the SDK with `ANDROID_HOME` or a
`local.properties` file containing `sdk.dir=...`.

```console
./gradlew :app:assembleDebug          # the APK lands in app/build/outputs/apk/debug
./gradlew :app:installDebug           # onto a connected device or emulator
./gradlew :domain:test                # the game rules, generators, solver and puzzles (plain JVM)
./gradlew :app:testDebugUnitTest      # data layer, text resources and the screenshot tour (Robolectric)
./gradlew :app:lintDebug
```

The app supports Android 7.0 (API 24) and up and targets API 37.

`:app:testDebugUnitTest` includes a tour that starts the app from a fresh install, makes a player
and opens every screen on a phone and a tablet. It saves a picture of each screen in
`app/build/screenshots`, which CI uploads with every run.

### Releases

Publishing a release on GitHub attaches a signed APK to it, `mathsprint-1.2.3.apk`, with its
SHA-256 checksum. CI builds it from the release's tag once the tests pass there. The tag must be a
version such as `v1.2.3` and point at a commit that has this workflow. The app's version comes from
the tag: `v1.2.3` is version 1.2.3 with version code 1002003, so each release installs over the one
before it.

Releases are signed with your own key, kept in four repository secrets. Make the key once:

```console
keytool -genkeypair -v -keystore mathsprint-release.jks -alias mathsprint -keyalg RSA -keysize 4096 -validity 10000
base64 -w0 mathsprint-release.jks > mathsprint-release.jks.b64    # macOS: base64 -i mathsprint-release.jks -o mathsprint-release.jks.b64
```

On Windows, this PowerShell line does the second step and copies the result to the clipboard:
`[Convert]::ToBase64String([IO.File]::ReadAllBytes("mathsprint-release.jks")) | Set-Clipboard`.

Then add these under the repository's **Settings → Secrets and variables → Actions**:

| Secret | Value |
| --- | --- |
| `MATHSPRINT_KEYSTORE_BASE64` | the contents of `mathsprint-release.jks.b64` (or the clipboard) |
| `MATHSPRINT_KEYSTORE_PASSWORD` | the password you gave `keytool` |
| `MATHSPRINT_KEY_ALIAS` | `mathsprint` |
| `MATHSPRINT_KEY_PASSWORD` | the same password: `keytool` uses one for the keystore and the key |

Keep the keystore and its password safe, outside the repository. Android installs an update only
when it is signed with the same key. If the key is lost, players have to uninstall the app, and
lose their progress, to install the next release. A release published before the secrets are set
gets no APK: its publish job fails and says which secrets are missing. Add them and re-run the job.

To sign a release build yourself, set `MATHSPRINT_KEYSTORE` to the keystore's path, set the other
three variables as above, and run `./gradlew :app:assembleRelease`. Without them, the release APK is
left unsigned.

## How it's built

- **`domain/`** is plain Kotlin with no Android code: question generators, answer checking, the
  game session engine, adaptive practice, the homework solver, puzzle generators, gamification
  rules and the repository interfaces. It produces text as `UiText` (a key and arguments), never as
  English strings, so every word the app shows lives in `strings.xml`.
- **`app/`** is Jetpack Compose with Material 3, Hilt, Navigation (type-safe routes), Room for
  profiles and progress, and DataStore for settings. Each screen has a view model that exposes a
  `StateFlow` of its state and a `SharedFlow` of one-off events such as sounds.

Sound effects are generated by `tools/make_sounds.py`, so there are no third-party audio licences.
The domain's text keys are generated from `strings_domain.xml` by `tools/gen_text_keys.py`.

## License

MIT. See [LICENSE](LICENSE).
