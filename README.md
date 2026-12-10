# Cycle

Cycle is an Android metronome and practice tracker for Adi tala, an eight-beat
cycle arranged as 4 + 2 + 2. It displays the beats in two groups of four, with
accents on beats 1 and 5.

## Features

- Free practice with adjustable tempo, 1x, 2x or 4x syllables per beat, and an
  optional four-beat count-in and selectable synthesized clave or classic tick
  sounds. The sound and metronome volume controls are available in both views
  and saved on the device; volume is also affected by system media volume.
  The click stays on the beat at every speed. The device volume buttons adjust
  media volume while the app is open.
- Use the top-bar view icon to switch to compact view for the current phrase,
  beats, cycle count, playback button, and the next phrase in multi-step
  exercises, along with its speed. Switch back to full view to change practice settings. The current
  exercise tempo appears beside the step progress in full view and in the
  header in compact view. Compact view shows the current cycle out of both the
  selected step's total and the exercise's total across all runs.
- Create and save exercises with multiple steps and a finite number of runs,
  optionally alternating direction or increasing tempo between runs. Adjust
  the run count on the main screen when an exercise is selected; this adjustment
  does not change the saved preset. Existing presets without a run count
  default to one run. Alternating runs reverse direction without repeating the
  endpoint step (for example, 1, 2, 3, 2, 1); a single-step exercise repeats
  its only step. Add pause steps anywhere in the sequence and set their length
  in beats. Pause steps are played at the start, between steps, and at the end
  just like other steps. The metronome continues during pauses, which do not
  count as exercise cycles. Pauses contribute to practice time, but a session
  without any completed cycles is not kept in session history.
  Steps default to 1x speed and follow the exercise tempo and ramp. Create
  phrases in the phrase library on the main screen, and choose one for each
  step. A phrase's name is generated from its four syllables, which can
  be repeated; tap a syllable to change it or hold and drag its handle to
  reorder it. Expand a step to see its phrase or
  pause beats and edit its settings. Editing a phrase updates exercises that use it the next
  time playback starts. Referenced phrases cannot be deleted until removed
  from exercises. Use the duplicate button to copy a step.
- Track practice time, cycles, sessions, daily goals, and statistics for days,
  weeks, months, or a custom date range.
- Add the Cycle home-screen widget to see today's practice time, cycles, and
  progress toward the daily goal, plus all-time practice time and cycles.
  Tap it to open the app. It updates at practice checkpoints and resets for
  the new local day. Signed-in users can tap the refresh button to check
  Firebase and combine cloud totals with unsynced local practice. Android can
  delay checks; the widget shows when cloud data was last checked. If a sync
  was interrupted, open the app to finish it. Widget checks are read-only;
  uploading local practice still happens when the app is open.
  When signed out, it shows local data and an invitation to sign in. Existing
  widgets may need to be resized on the home screen to use the larger layout.
- Store practice data locally and optionally sign in with Google to sync it
  through Firebase.

## Setup

1. Open the project in Android Studio and install Android SDK 35 and Android
   SDK Build-Tools 36.0.0. The app supports Android 7.0 (API 24) and later.
2. Use a JDK compatible with the Gradle wrapper. The checked-in Gradle daemon
   configuration specifies JDK 25 and can provision it through the configured
   toolchain resolver.
3. Create or select a Firebase project and register an Android app with the
   package name `dev.donte.panlin.cycle`. Download `google-services.json` and
   place it in `app\google-services.json`.
4. To use sync, enable Google sign-in in Firebase Authentication, register the
   appropriate signing certificate SHA fingerprints for your Android app,
   create a Cloud Firestore database, and publish the project's
   `firestore.rules`. After enabling Google sign-in, download the updated
   Firebase configuration so it includes the required OAuth client.
5. Sync the Gradle project and run the app from Android Studio.

`google-services.json` and other local configuration and signing files are
excluded from version control. The Firebase configuration is required for the
build even when using the app without signing in.

## Build and test

From the project directory on Windows:

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:testDebugUnitTest
```

See [FIRESTORE.md](FIRESTORE.md) for sync behavior, data structure, statistics,
and security rules.
