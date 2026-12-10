# Firestore data

Before building, register the Android app with your Firebase project and place
its downloaded `google-services.json` in `app/`. This local configuration is
intentionally excluded from version control.

Each signed-in user owns the following documents:

- `users/{uid}/exercises/settings`: saved exercises, the phrase library, and the daily goal.

- `users/{uid}/stats/summary`: lifetime totals.
- `users/{uid}/stats/exercise_{hash}`: totals for one exercise.
- `users/{uid}/stats/session_{hash}`: one completed practice session, with Firestore timestamps `startDate` and `endDate`, `durationSeconds`, `cycles`, `practiceType` (`exercise` or `free`), and nullable `exerciseName`. Historical sessions without a recorded end have a null `endDate`; an interrupted session uses its last saved practice checkpoint if available.
- `users/{uid}/stats/day_{hash}` and `hour_{hash}`: totals for a local day or hour and exercise. Free practice has a null exercise name. Hours include the UTC offset, so repeated daylight-saving hours remain distinct.

Exercises can optionally loop their steps forward and backward without repeating the endpoints. This setting is included in local backups and synced exercise payloads; exercises saved before it existed retain the normal forward loop.

Pause steps are stored in the exercise payload with their duration in beats.
They participate in repeats and alternating direction like phrase steps but
do not contribute cycles. Pauses are included in practice time; sessions
without a completed cycle are not retained in session history.

The phrase library is included in local backups and the settings
payload. Exercise steps reference phrases by ID; playback resolves the latest
version when it starts. Concurrent changes to different phrases are merged.
When the same phrase is changed on multiple devices, the
change being synced last wins. A phrase deleted concurrently with an exercise
edit may need to be reselected in the builder.

Statistics documents expose their type, time, exercise name and applicable numeric values as Firestore fields, as well as a payload used by the app. IDs are deterministic hashes of their keys. Historical daily records are not assigned invented hourly values.
No averages are stored; calculate them from the relevant records when needed.

For a weekly mean per day, query `stats` for `type == "day"` and a local `day` range covering the week, sum the numeric fields across exercises and free practice, then divide by seven (or by the number of practiced days if that is the intended metric). Firestore's `average` on these documents instead averages individual exercise/day records, not daily totals, and Firestore does not group those records by day or week. Calendar days use the device's local date at practice time; hourly records retain their UTC offsets. Cross-user aggregation requires a trusted backend with appropriate access; the user-scoped security rules do not allow clients to read other users' data.

The statistics screen calculates week (Monday–Sunday) and calendar-month summaries for the selected date from local synced data. Daily averages include all calendar days in the period, including days without practice. Days practiced have recorded seconds or cycles; goals met and longest streak use the current daily goal even for past days. Session summaries count completed sessions by their start date in the device's current time zone, exclude active sessions, and average their full recorded durations. This can differ from daily totals for sessions spanning midnight or after a time-zone change.

The custom date range includes both selected dates and displays per-exercise and free-practice totals, days practiced, completed session counts, and average session durations using the same rules.

Sync applies each changed document with a transaction and a per-operation marker. Markers are retained to prevent a delayed transaction from applying the same change again, even after the local baseline is saved. While the app is visible and playback is stopped, sync runs on return to the app, shortly after local changes, and about every five minutes to fetch remote changes. Sync is paused during playback and while the app is not visible; it resumes when playback stops or the app returns. Transient network and Firestore errors are logged and retried about once a minute while sync is active without displaying an error. Other failures remain visible. Firestore read usage grows with the number of records; operation markers also accumulate over time.

During playback, practice data is saved locally approximately every 15 seconds and when playback stops. If the process is interrupted, up to approximately 15 seconds of recent practice statistics may be lost.

On first sync, the app migrates the former `users/{uid}/cycle/data` document. Migration markers prevent duplicate imports after interruption; the original payload is removed only after all records have been migrated. Update all devices before syncing: an older app can still write the former document. If it changes during migration, sync stops rather than silently mixing versions and requires manual recovery.

Existing session documents are updated with the new queryable fields during sync. Duration remains measured by the monotonic clock, so it can differ from the difference between wall-clock timestamps when the device clock changes.

Publish `firestore.rules` in the Firebase console or through your Firebase deployment configuration. The rules must permit a signed-in user to access their own subtree, including the `exercises`, `stats`, and `cycleSyncOperations` collections.
