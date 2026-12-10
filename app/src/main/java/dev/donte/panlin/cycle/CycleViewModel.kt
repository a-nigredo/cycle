package dev.donte.panlin.cycle

import android.app.Application
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class MetronomeSound(val label: String) {
    CLAVE("Clave"),
    CLASSIC("Classic tick")
}

class CycleViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = practicePreferences(app)
    private val soundPool = SoundPool.Builder()
        .setMaxStreams(2)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
        .build()
    val audioReady = MutableStateFlow(false)
    val metronomeSound = MutableStateFlow(
        MetronomeSound.entries.firstOrNull { it.name == prefs.getString("metronome_sound", MetronomeSound.CLAVE.name) }
            ?: MetronomeSound.CLAVE
    )
    val availableSounds = MutableStateFlow<Set<MetronomeSound>>(emptySet())
    private val loadedSounds = mutableSetOf<Int>()
    private val tickSound: Int
    private val accentSound: Int
    private val classicTickSound: Int
    private val classicAccentSound: Int
    init {
        soundPool.setOnLoadCompleteListener { _, sampleId, result ->
            if (result == 0) {
                loadedSounds.add(sampleId)
                updateAudioReady()
            } else {
                status.value = "Could not load metronome sounds."
                Log.e("Cycle", "Failed to load metronome sound: $sampleId, error $result")
            }
        }
        tickSound = soundPool.load(app, R.raw.metronome_tick, 1)
        accentSound = soundPool.load(app, R.raw.metronome_accent, 1)
        classicTickSound = soundPool.load(app, R.raw.classic_tick, 1)
        classicAccentSound = soundPool.load(app, R.raw.classic_accent, 1)
    }
    private val handler = Handler(Looper.getMainLooper())
    private val snapshotWriter = LatestSnapshotWriter(onError = { error ->
        Log.e("Cycle", "Could not save practice data", error)
        status.value = "Could not save practice data on this device."
    })
    private var ticker: Job? = null

    val draft = MutableStateFlow(ExerciseDraft())
    val applied = MutableStateFlow<Exercise?>(null)
    val freePhrase = MutableStateFlow(defaultPhrase())
    val isPlaying = MutableStateFlow(false)
    val isCountIn = MutableStateFlow(false)
    val countInBeat = MutableStateFlow(0)
    val currentBeat = MutableStateFlow(0)
    val currentSub = MutableStateFlow(0)
    val activePhraseSlot = MutableStateFlow(-1)
    val activeStepIndex = MutableStateFlow(0)
    val activeStepCycleCount = MutableStateFlow(0)
    internal val pauseProgress = MutableStateFlow<PauseProgress?>(null)
    val completedExerciseRuns = MutableStateFlow(0)
    val exerciseStarted = MutableStateFlow(false)
    val completedCycles = MutableStateFlow(0L)
    val displayedCycle = MutableStateFlow(1L)
    val generalBpm = MutableStateFlow(90)
    val exerciseBpm = MutableStateFlow(90)
    val playingExerciseBpm = MutableStateFlow(90)
    val speed = MutableStateFlow(1)
    val clickVolume = MutableStateFlow(prefs.getInt("click_volume", 100).coerceIn(0, 100))
    val useCountIn = MutableStateFlow(true)
    val exerciseName = MutableStateFlow("")
    val hasUnappliedChanges = MutableStateFlow(false)
    val status = MutableStateFlow("")
    val builderStatus = MutableStateFlow("")
    val sessionCycles = MutableStateFlow(0L)
    val sessionSeconds = MutableStateFlow(0L)
    private var accountId: String? = FirebaseAuth.getInstance().currentUser?.uid
    val data = MutableStateFlow(recoverInterruptedSession(loadInitialData(accountId)))
    val syncError = MutableStateFlow<String?>(null)
    val manualSyncing = MutableStateFlow(false)
    private var syncJob: Job? = null
    private var syncGeneration = 0
    private var appVisible = false
    private val syncRequests = Channel<Unit>(Channel.CONFLATED)

    private val tickScheduler = TickScheduler()
    private var beatSpeed = 1
    private var inCountIn = false
    private var nextCountInBeat = 0
    private val playbackCycle = PlaybackCycle()
    private val stepPause = StepPause()
    private var stepDirection = 1
    private var loadedPresetName: String? = null
    private var practiceStartedElapsed = 0L
    private var lastPracticeCheckpointElapsed = 0L

    init {
        if (accountId != null) switchAccount(accountId)
        StatsWidgetProvider.refresh(app)
    }

    private fun storageKey(uid: String?) = practiceStorageKey(uid)
    private fun baselineKey(uid: String) = "baseline_$uid"

    private fun loadInitialData(uid: String?): PersistentData {
        val saved = loadData(uid)
        if (uid == null || !prefs.contains(storageKey(null))) return saved
        val merged = mergePractice(PersistentData(), loadData(null), saved)
        if (!prefs.edit().putString(storageKey(uid), encodeData(merged)).remove(storageKey(null)).commit()) {
            error("Could not save local practice data for this account.")
        }
        return merged
    }

    fun switchAccount(uid: String?) {
        if (isPlaying.value) stop()
        syncGeneration++
        syncJob?.cancel()
        val previous = accountId
        if (previous != uid) {
            snapshotWriter.invalidate()
            prefs.edit().putString(storageKey(previous), encodeData(data.value)).apply()
            val stored = loadData(uid)
            val merged = if (uid != null && previous == null) mergePractice(PersistentData(), data.value, stored) else stored
            val editor = prefs.edit().putString(storageKey(uid), encodeData(merged))
            if (uid != null && previous == null) editor.remove(storageKey(null))
            editor.apply()
            data.value = recoverInterruptedSession(merged)
            accountId = uid
            StatsWidgetProvider.refreshAfterSync(getApplication())
            applied.value = null
            exerciseStarted.value = false
            resetDraft()
            completedCycles.value = 0
            displayedCycle.value = 1
        }
        syncError.value = null
        restartSync()
    }

    fun setAppVisible(visible: Boolean) {
        if (appVisible == visible) return
        appVisible = visible
        restartSync()
    }

    fun requestSync() {
        if (accountId != null && appVisible && !isPlaying.value) {
            manualSyncing.value = true
            syncRequests.trySend(Unit)
        }
    }

    private fun restartSync() {
        syncJob?.cancel()
        syncJob = null
        manualSyncing.value = false
        val uid = accountId
        if (uid != null && appVisible && !isPlaying.value) {
            val generation = syncGeneration
            syncJob = viewModelScope.launch {
                while (syncRequests.tryReceive().isSuccess) { }
                while (isActive && generation == syncGeneration) {
                    try {
                        try {
                            synchronize(uid, generation)
                        } finally {
                            manualSyncing.value = false
                        }
                        withTimeoutOrNull(300000) {
                            syncRequests.receive()
                            delay(2000)
                        }
                    } catch (error: TimeoutCancellationException) {
                        Log.w("CycleSync", "Sync timed out; retrying", error)
                        syncError.value = null
                        delay(60000)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        if (isRetryableSyncFailure(error)) {
                            Log.w("CycleSync", "Transient sync failure; retrying", error)
                            syncError.value = null
                        } else {
                            Log.e("CycleSync", "Firestore sync failed", error)
                            syncError.value = "Sync failed: ${error.localizedMessage ?: error.javaClass.simpleName}. Retrying."
                        }
                        delay(60000)
                    }
                }
            }
        }
    }

    private suspend fun synchronize(uid: String, generation: Int) {
        val pendingKey = "pending_$uid"
        val db = FirebaseFirestore.getInstance()
        val user = db.collection("users").document(uid)
        val legacy = user.collection("cycle").document("data")
        val exercises = user.collection("exercises").document("settings")
        val stats = user.collection("stats")

        fun destination(record: CloudRecord): DocumentReference =
            if (record.type == "settings") exercises else stats.document(record.id)

        fun fields(record: CloudRecord): Map<String, Any?> =
            record.fields + mapOf("type" to record.type, "payload" to encodeData(record.data))

        fun parseRecord(id: String, type: String?, payload: String?): CloudRecord {
            check(type != null && payload != null) { "Invalid Firestore record: $id" }
            return cloudRecords(decodeData(payload)).singleOrNull { it.id == id && it.type == type }
                ?: error("Invalid Firestore record: $id")
        }

        // A pending operation from the previous sync format may already have committed.
        val oldPending = prefs.getString(pendingKey, null)?.let(::JSONObject)
        if (oldPending != null && !oldPending.optBoolean("split", false)) {
            val marker = user.collection("cycleSyncOperations").document(oldPending.getString("id"))
            val oldResult = withTimeout(20000) { marker.get(Source.SERVER).await() }.getString("payload")
            if (oldResult != null) {
                if (generation != syncGeneration || accountId != uid) return
                val oldSnapshot = decodeData(oldPending.getString("snapshot"))
                val rebased = mergePractice(oldSnapshot, data.value, decodeData(oldResult))
                snapshotWriter.invalidate()
                if (!prefs.edit().putString(storageKey(uid), encodeData(rebased))
                        .putString(baselineKey(uid), oldResult).remove(pendingKey).commit()) {
                    saveData()
                    error("Could not save previous sync result.")
                }
                data.value = rebased
                StatsWidgetProvider.refreshAfterSync(getApplication())
            }
        }

        val legacyPayload = withTimeout(20000) { legacy.get(Source.SERVER).await() }.getString("payload")
        if (legacyPayload != null) {
            val migrationRoot = user.collection("cycleSyncOperations").document("legacy-split-v1")
            val fingerprint = cloudPayloadHash(legacyPayload)
            withTimeout(20000) {
                db.runTransaction { transaction ->
                    val old = transaction.get(legacy)
                    val lock = transaction.get(migrationRoot)
                    if (old.getString("payload") != null) {
                        check(old.getString("payload") == legacyPayload) { "Legacy data changed during migration." }
                        if (lock.exists()) {
                            check(lock.getString("fingerprint") == fingerprint) { "Legacy data changed during migration; manual recovery is required." }
                        } else {
                            transaction.set(migrationRoot, mapOf("fingerprint" to fingerprint))
                        }
                    }
                }.await()
            }
            val migration = migrationRoot.collection("records")
            for (record in cloudRecords(decodeData(legacyPayload).copy(activeSession = null))) {
                val target = destination(record)
                val marker = migration.document("${record.type}_${record.id}")
                withTimeout(20000) {
                    db.runTransaction { transaction ->
                        val old = transaction.get(legacy)
                        val done = transaction.get(marker)
                        val remote = transaction.get(target)
                        if (old.getString("payload") != null && !done.exists()) {
                            check(old.getString("payload") == legacyPayload) { "Legacy data changed during migration; manual recovery is required." }
                            val remoteData = if (remote.exists()) parseRecord(target.id, remote.getString("type"), remote.getString("payload")).data else PersistentData()
                            val merged = mergePractice(PersistentData(), record.data, remoteData).copy(activeSession = null)
                            val result = cloudRecords(merged).singleOrNull { it.id == record.id && it.type == record.type }
                                ?: error("Could not migrate Firestore record ${record.id}")
                            transaction.set(target, fields(result))
                            transaction.set(marker, mapOf("done" to true))
                        }
                    }.await()
                }
            }
            withTimeout(20000) {
                db.runTransaction { transaction ->
                    val old = transaction.get(legacy)
                    if (old.getString("payload") != null) {
                        check(old.getString("payload") == legacyPayload) { "Legacy data changed during migration; retrying." }
                        transaction.set(legacy, mapOf("migrated" to true))
                    }
                }.await()
            }
        }

        val current = decodeData(encodeData(data.value))
        val currentBase = prefs.getString(baselineKey(uid), null)?.let(::decodeData) ?: PersistentData()
        var pending = prefs.getString(pendingKey, null)?.let(::JSONObject)
        if (pending == null && current.copy(activeSession = null) != currentBase.copy(activeSession = null)) {
            pending = JSONObject().put("id", UUID.randomUUID().toString())
                .put("snapshot", encodeData(current)).put("base", encodeData(currentBase)).put("split", true)
            if (!prefs.edit().putString(pendingKey, pending.toString()).commit()) error("Could not save pending sync.")
        } else if (pending != null && !pending.optBoolean("split", false)) {
            pending.put("split", true)
            if (!prefs.edit().putString(pendingKey, pending.toString()).commit()) error("Could not update pending sync.")
        }
        val snapshot = pending?.getString("snapshot")?.let(::decodeData) ?: current
        val base = pending?.getString("base")?.let(::decodeData) ?: currentBase
        if (pending != null) {
            val before = cloudRecords(base).associateBy { it.type to it.id }
            val after = cloudRecords(snapshot).associateBy { it.type to it.id }
            val operation = user.collection("cycleSyncOperations").document(pending.getString("id")).collection("records")
            for (key in before.keys + after.keys) {
                val prior = before[key]
                val changed = after[key]
                if (prior?.data == changed?.data) continue
                val record = changed ?: prior ?: error("Missing sync record.")
                val target = destination(record)
                val marker = operation.document("${record.type}_${record.id}")
                withTimeout(20000) {
                    db.runTransaction { transaction ->
                        val done = transaction.get(marker)
                        val remote = transaction.get(target)
                        if (!done.exists()) {
                            val remoteData = if (remote.exists()) parseRecord(target.id, remote.getString("type"), remote.getString("payload")).data else PersistentData()
                            val merged = mergePractice(prior?.data ?: PersistentData(), changed?.data ?: PersistentData(), remoteData).copy(activeSession = null)
                            val result = cloudRecords(merged).singleOrNull { it.id == record.id && it.type == record.type }
                            if (result != null) transaction.set(target, fields(result))
                            transaction.set(marker, mapOf("done" to true))
                        }
                    }.await()
                }
            }
        }
        val exerciseDocument = withTimeout(20000) { exercises.get(Source.SERVER).await() }
        val statsDocuments = withTimeout(20000) { stats.get(Source.SERVER).await() }
        val records = mutableListOf<CloudRecord>()
        if (exerciseDocument.exists()) records.add(parseRecord(exerciseDocument.id, exerciseDocument.getString("type"), exerciseDocument.getString("payload")))
        for (document in statsDocuments.documents) {
            val record = parseRecord(document.id, document.getString("type"), document.getString("payload"))
            if (record.type == "session" && !document.contains("startDate")) {
                withTimeout(20000) {
                    db.runTransaction { transaction ->
                        val latest = transaction.get(document.reference)
                        if (latest.exists() && !latest.contains("startDate")) {
                            val currentRecord = parseRecord(latest.id, latest.getString("type"), latest.getString("payload"))
                            transaction.update(document.reference, currentRecord.fields)
                        }
                    }.await()
                }
            }
            records.add(record)
        }
        val synced = combineCloudRecords(records)
        if (generation != syncGeneration || accountId != uid) return
        val rebased = mergePractice(snapshot, data.value, synced)
        snapshotWriter.invalidate()
        if (!prefs.edit().putString(storageKey(uid), encodeData(rebased)).putString(baselineKey(uid), encodeData(synced)).remove(pendingKey).commit()) {
            saveData()
            error("Could not save sync result.")
        }
        data.value = rebased
        StatsWidgetProvider.refreshAfterSync(getApplication())
        syncError.value = null
    }

    fun currentDisplayPhrase(): MutableList<String> {
        val ex = applied.value
        if (ex != null && ex.steps.isNotEmpty()) return ex.steps.getOrNull(activeStepIndex.value)?.phrase ?: freePhrase.value
        return freePhrase.value
    }

    fun nextStep(): ExerciseStep? {
        val ex = applied.value ?: return null
        if (ex.steps.isEmpty()) return null
        val next = nextExerciseStep(activeStepIndex.value, stepDirection, ex.steps.size, completedExerciseRuns.value, ex.repeat, ex.alternateDirection)
        return next?.let { ex.steps[it.index] }
    }

    fun markChanged() { hasUnappliedChanges.value = true }

    fun setGeneralBpm(value: Int) { generalBpm.value = value.coerceIn(30, 300) }
    fun setExerciseBpm(value: Int) { exerciseBpm.value = value.coerceIn(30, 300); draft.value = draft.value.copy(bpm = exerciseBpm.value, rampTarget = draft.value.rampTarget.coerceAtLeast(exerciseBpm.value)); markChanged() }
    fun setExerciseName(value: String) {
        if (!acceptsExerciseNameEdit(exerciseName.value, value)) return
        exerciseName.value = value
        draft.value = draft.value.copy(name = value)
        markChanged()
    }
    fun setDraftRepeat(value: Int) { draft.value = draft.value.copy(repeat = value.coerceIn(1, MAX_EXERCISE_RUNS)); markChanged() }
    fun setAppliedRepeat(value: Int) {
        if (isPlaying.value) return
        val ex = applied.value ?: return
        val repeat = value.coerceIn(1, MAX_EXERCISE_RUNS)
        if (ex.repeat == repeat) return
        applied.value = ex.copy(repeat = repeat)
        activeStepIndex.value = 0
        activeStepCycleCount.value = 0
        stepDirection = 1
        playingExerciseBpm.value = ex.bpm
        completedExerciseRuns.value = 0
        exerciseStarted.value = false
    }
    fun setAlternateDirection(value: Boolean) { draft.value = draft.value.copy(alternateDirection = value); markChanged() }
    fun setRampEnabled(value: Boolean) { draft.value = draft.value.copy(rampEnabled = value); markChanged() }
    fun setRampIncrement(value: Int) { draft.value = draft.value.copy(rampIncrement = value.coerceIn(1, 50)); markChanged() }
    fun setRampTarget(value: Int) { draft.value = draft.value.copy(rampTarget = value.coerceIn(draft.value.bpm, 300)); markChanged() }
    fun setDailyGoal(minutes: Int) { data.value = data.value.copy(dailyGoalMinutes = minutes.coerceIn(1, 1440)); saveData() }
    fun setCountIn(value: Boolean) { useCountIn.value = value }
    fun setClickVolume(value: Int) {
        val volume = value.coerceIn(0, 100)
        clickVolume.value = volume
        prefs.edit().putInt("click_volume", volume).apply()
    }
    fun setMetronomeSound(value: MetronomeSound) {
        if (value !in availableSounds.value) {
            status.value = "Metronome sound is not ready."
            return
        }
        metronomeSound.value = value
        prefs.edit().putString("metronome_sound", value.name).apply()
        updateAudioReady()
    }

    private fun updateAudioReady() {
        availableSounds.value = MetronomeSound.entries.filterTo(mutableSetOf()) { sound ->
            val (tick, accent) = soundSamples(sound)
            tick in loadedSounds && accent in loadedSounds
        }
        audioReady.value = metronomeSound.value in availableSounds.value
    }

    private fun soundSamples(sound: MetronomeSound = metronomeSound.value): Pair<Int, Int> = when (sound) {
        MetronomeSound.CLAVE -> tickSound to accentSound
        MetronomeSound.CLASSIC -> classicTickSound to classicAccentSound
    }
    fun setSpeed(value: Int) {
        if (value in listOf(1, 2, 4)) speed.value = value
    }

    fun randomizeCurrent() {
        if (applied.value == null) freePhrase.value = generateStrictPermutation(freePhrase.value)
    }

    fun addStep() {
        val phrase = data.value.phrases.firstOrNull()
        if (phrase == null) {
            builderStatus.value = "Create a phrase before adding a step."
            return
        }
        val steps = draft.value.steps.toMutableList()
        steps.add(newExerciseStep().copy(phrase = phrase.syllables.toMutableList(), phraseId = phrase.id))
        draft.value = draft.value.copy(steps = steps)
        markChanged()
    }

    fun addPauseStep() {
        val steps = draft.value.steps.toMutableList()
        steps.add(newPauseStep())
        draft.value = draft.value.copy(steps = steps)
        markChanged()
    }

    fun duplicateStep(stepIndex: Int) {
        val step = draft.value.steps.getOrNull(stepIndex) ?: return
        val steps = draft.value.steps.toMutableList()
        steps.add(stepIndex + 1, step.duplicate())
        draft.value = draft.value.copy(steps = steps)
        markChanged()
    }

    fun selectStepPhrase(stepIndex: Int, phraseId: String) {
        val step = draft.value.steps.getOrNull(stepIndex) ?: return
        val phrase = data.value.phrases.firstOrNull { it.id == phraseId } ?: return
        val steps = draft.value.steps.toMutableList()
        steps[stepIndex] = step.copy(phrase = phrase.syllables.toMutableList(), phraseId = phrase.id)
        draft.value = draft.value.copy(steps = steps)
        markChanged()
    }

    fun savePhrase(id: String?, syllables: List<String>): Boolean {
        if (!isValidPhrase(syllables)) {
            builderStatus.value = "A phrase must contain four valid syllables."
            return false
        }
        val phrases = data.value.phrases.toMutableList()
        val phraseIndex = phrases.indexOfFirst { it.id == id }
        if (id != null && phraseIndex < 0) { builderStatus.value = "Phrase no longer exists."; return false }
        val phrase = SavedPhrase(id ?: UUID.randomUUID().toString(), phraseDisplayName(syllables), syllables.toList())
        if (phraseIndex < 0) phrases.add(phrase) else phrases[phraseIndex] = phrase
        data.value = data.value.copy(phrases = phrases)
        saveData()
        builderStatus.value = "Phrase saved."
        return true
    }

    fun deletePhrase(id: String): Boolean {
        if (phraseInUse(id)) {
            builderStatus.value = "Remove this phrase from saved and draft exercises, and exit any active exercise before deleting."
            return false
        }
        if (data.value.phrases.none { it.id == id }) { builderStatus.value = "Phrase no longer exists."; return false }
        data.value = data.value.copy(phrases = data.value.phrases.filterNot { it.id == id })
        saveData()
        builderStatus.value = "Phrase deleted."
        return true
    }

    private fun phraseInUse(id: String): Boolean =
        draft.value.steps.any { it.phraseId == id } ||
            data.value.presets.any { exercise -> exercise.steps.any { it.phraseId == id } } ||
            applied.value?.steps?.any { it.phraseId == id } == true

    fun updateStepCycles(stepIndex: Int, cycles: Int) {
        val step = draft.value.steps.getOrNull(stepIndex) ?: return
        val steps = draft.value.steps.toMutableList()
        steps[stepIndex] = step.copy(cycles = cycles.coerceAtLeast(1))
        draft.value = draft.value.copy(steps = steps)
        markChanged()
    }

    fun updateStepPause(stepIndex: Int, beats: Int) {
        val step = draft.value.steps.getOrNull(stepIndex) ?: return
        val steps = draft.value.steps.toMutableList()
        if (!step.isPause) return
        steps[stepIndex] = step.copy(pauseBeats = beats.coerceAtLeast(1))
        draft.value = draft.value.copy(steps = steps)
        markChanged()
    }

    fun updateStepSpeed(stepIndex: Int, speed: Int) {
        if (speed !in listOf(1, 2, 4)) return
        val step = draft.value.steps.getOrNull(stepIndex) ?: return
        val steps = draft.value.steps.toMutableList()
        steps[stepIndex] = step.copy(speed = speed)
        draft.value = draft.value.copy(steps = steps)
        markChanged()
    }

    fun moveStep(stepIndex: Int, delta: Int) {
        val target = stepIndex + delta
        if (target !in draft.value.steps.indices) return
        val steps = draft.value.steps.toMutableList()
        val item = steps.removeAt(stepIndex)
        steps.add(target, item)
        draft.value = draft.value.copy(steps = steps)
        markChanged()
    }

    fun deleteStep(stepIndex: Int) {
        if (stepIndex !in draft.value.steps.indices) return
        val steps = draft.value.steps.toMutableList()
        steps.removeAt(stepIndex)
        draft.value = draft.value.copy(steps = steps)
        markChanged()
    }

    fun applyDraft() {
        if (exerciseNameLength(draft.value.name.trim()) > MAX_EXERCISE_NAME_LENGTH) {
            builderStatus.value = "Exercise names must be at most $MAX_EXERCISE_NAME_LENGTH characters."
            return
        }
        val ex = Exercise(
            draft.value.name.trim().ifBlank { "Custom Exercise" },
            draft.value.bpm,
            draft.value.steps.map { it.copy(phrase = it.phrase.toMutableList(), cycles = it.cycles.coerceAtLeast(1)) },
            draft.value.rampEnabled, draft.value.rampIncrement, draft.value.rampTarget, draft.value.alternateDirection, draft.value.repeat
        )
        if (applyExercise(ex)) hasUnappliedChanges.value = false
    }

    fun applyPreset(preset: Exercise) {
        applyExercise(preset.copy(steps = preset.steps.map { it.copy(phrase = it.phrase.toMutableList(), cycles = it.cycles.coerceAtLeast(1)) }))
    }

    private fun applyExercise(ex: Exercise): Boolean {
        if (ex.steps.isEmpty()) { status.value = "Cannot use an exercise without steps."; return false }
        if (missingExercisePhrases(ex, data.value.phrases)) {
            status.value = "An exercise phrase is missing. Choose another phrase in the builder."
            return false
        }
        val wasPlaying = isPlaying.value
        if (wasPlaying) stop()
        applied.value = resolveExercisePhrases(ex, data.value.phrases)
        exerciseStarted.value = false
        playingExerciseBpm.value = ex.bpm
        stepDirection = 1
        activeStepIndex.value = 0
        activeStepCycleCount.value = 0
        completedExerciseRuns.value = 0
        completedCycles.value = 0
        displayedCycle.value = 1
        status.value = ""
        if (wasPlaying) start()
        return true
    }

    fun exitExerciseMode() {
        val wasPlaying = isPlaying.value
        if (wasPlaying) stop()
        applied.value = null
        exerciseStarted.value = false
        freePhrase.value = defaultPhrase()
        activeStepIndex.value = 0
        activeStepCycleCount.value = 0
        completedExerciseRuns.value = 0
        currentBeat.value = 0
        currentSub.value = 0
        countInBeat.value = 0
        activePhraseSlot.value = -1
        playbackCycle.reset()
        completedCycles.value = 0
        displayedCycle.value = 1
        status.value = ""
        if (wasPlaying) start()
    }

    fun start() {
        if (isPlaying.value) return
        if (!audioReady.value) { status.value = "Metronome sounds are not ready."; return }
        if (applied.value?.let { missingExercisePhrases(it, data.value.phrases) } == true) {
            status.value = "An exercise phrase is missing. Choose another phrase in the builder."
            return
        }
        syncJob?.cancel()
        syncJob = null
        applied.value = applied.value?.let { resolveExercisePhrases(it, data.value.phrases) }
        if (applied.value == null) {
            activeStepIndex.value = 0
        } else {
            activeStepIndex.value = 0
            activeStepCycleCount.value = 0
        }
        isPlaying.value = true
        stepDirection = 1
        completedExerciseRuns.value = 0
        applied.value?.let { playingExerciseBpm.value = it.bpm }
        displayedCycle.value = completedCycles.value + 1
        currentBeat.value = 0
        playbackCycle.reset()
        stepPause.start(applied.value?.steps?.firstOrNull()?.takeIf { it.isPause }?.pauseBeats ?: 0)
        pauseProgress.value = null
        currentSub.value = 0
        activePhraseSlot.value = -1
        inCountIn = useCountIn.value
        exerciseStarted.value = applied.value != null && !inCountIn
        nextCountInBeat = 0
        tickScheduler.reset(SystemClock.uptimeMillis())
        if (inCountIn) {
            isCountIn.value = true
            countInBeat.value = 0
        } else {
            isCountIn.value = false
        }
        scheduleTick()
        ticker = CoroutineScope(Dispatchers.Main).launch {
            while (isActive && isPlaying.value) {
                delay(1000)
                if (!inCountIn) {
                    updatePracticeTime()
                }
            }
        }
    }

    fun stop() = stopPlayback(preserveDisplay = false)

    private fun stopPlayback(preserveDisplay: Boolean) {
        val wasPlaying = isPlaying.value
        if (wasPlaying) updatePracticeTime()
        isPlaying.value = false
        isCountIn.value = false
        inCountIn = false
        stepPause.start(0)
        pauseProgress.value = null
        if (!preserveDisplay) activePhraseSlot.value = -1
        handler.removeCallbacksAndMessages(null)
        ticker?.cancel()
        if (wasPlaying) {
            data.value.activeSession?.let { session ->
                val sessions = if (session.cycles > 0) data.value.sessions + session.copy(endedAt = System.currentTimeMillis()) else data.value.sessions
                data.value = data.value.copy(sessions = sessions, activeSession = null)
            }
        }
        saveData()
        if (wasPlaying) restartSync()
    }

    private val tickRunnable = object : Runnable {
        override fun run() { scheduleTick() }
    }

    private fun scheduleTick() {
        if (!isPlaying.value) return
        if (inCountIn && nextCountInBeat == BEATS_PER_GROUP) {
            inCountIn = false
            isCountIn.value = false
            exerciseStarted.value = applied.value != null
            currentBeat.value = 0
            currentSub.value = 0
        }
        if (!inCountIn && playbackCycle.isComplete) {
            onCycleCompleted()
            if (!isPlaying.value) return
        }
        var pause = if (!inCountIn) stepPause.nextBeat() else null
        if (!inCountIn && applied.value?.steps?.getOrNull(activeStepIndex.value)?.isPause == true && pause == null) {
            advanceExerciseStep()
            if (!isPlaying.value) return
            pause = stepPause.nextBeat()
        }
        pauseProgress.value = pause
        if (currentSub.value == 0) {
            beatSpeed = applied.value?.steps?.getOrNull(activeStepIndex.value)?.speed ?: speed.value
        }
        val speedFactor = subdivisionsForSpeed(beatSpeed)
        if (!inCountIn && data.value.activeSession == null) {
            practiceStartedElapsed = SystemClock.elapsedRealtime()
            lastPracticeCheckpointElapsed = practiceStartedElapsed
            data.value = data.value.copy(activeSession = PracticeSession(
                id = UUID.randomUUID().toString(),
                startedAt = System.currentTimeMillis(),
                exerciseName = applied.value?.name,
                bpm = activeBpm()
            ))
        }
        val subdivisions = if (inCountIn) {
            val beat = nextCountInBeat++
            countInBeat.value = beat
            playClick(beat == 0)
            1
        } else if (pause != null) {
            activePhraseSlot.value = -1
            currentBeat.value = (pause.beat - 1) % BEATS_PER_CYCLE
            playClick(isAccentedBeat(currentBeat.value))
            1
        } else {
            val beat = playbackCycle.beat
            currentBeat.value = beat
            if (isBeatClick(currentSub.value)) playClick(isAccentedBeat(beat))
            val slot = (beat * speedFactor + currentSub.value) % 4
            activePhraseSlot.value = slot
            currentSub.value++
            val lastInBeat = currentSub.value >= speedFactor
            playbackCycle.recordSubdivision(lastInBeat)
            if (lastInBeat) {
                currentSub.value = 0
            }
            speedFactor
        }
        val deadline = tickScheduler.nextDeadline(activeBpm(), subdivisions, SystemClock.uptimeMillis())
        handler.postAtTime(tickRunnable, deadline)
    }

    private fun activeBpm(): Int = if (applied.value != null) playingExerciseBpm.value else generalBpm.value

    private fun updatePracticeTime() {
        val session = data.value.activeSession ?: return
        val nowElapsed = SystemClock.elapsedRealtime()
        val seconds = ((nowElapsed - practiceStartedElapsed) / 1000).coerceAtLeast(session.seconds)
        val delta = seconds - session.seconds
        if (delta == 0L) return
        sessionSeconds.value += delta
        data.value.lifetimeSeconds += delta
        var daily = data.value.dailyPractice
        val now = System.currentTimeMillis()
        splitPracticeSeconds(now, delta).forEach { (day, daySeconds) ->
            daily = addDailyPractice(daily, day, session.exerciseName, seconds = daySeconds)
        }
        var hourly = data.value.hourlyPractice
        splitPracticeHours(now, delta).forEach { (hour, hourSeconds) ->
            hourly = addHourlyPractice(hourly, hour, session.exerciseName, seconds = hourSeconds)
        }
        session.exerciseName?.let { name ->
            val stats = data.value.byExercise.getOrPut(name) { ExerciseStats(lastBpm = activeBpm()) }
            stats.seconds += delta
            stats.lastBpm = activeBpm()
        }
        data.value = data.value.copy(activeSession = session.copy(seconds = seconds, bpm = activeBpm(), endedAt = now), dailyPractice = daily, hourlyPractice = hourly)
        if (practiceCheckpointDue(lastPracticeCheckpointElapsed, nowElapsed)) {
            saveData()
            lastPracticeCheckpointElapsed = nowElapsed
        }
    }

    private fun playClick(accent: Boolean) {
        val volume = clickVolume.value / 100f
        if (volume == 0f) return
        val (tick, accentedTick) = soundSamples()
        if (soundPool.play(if (accent) accentedTick else tick, volume, volume, 1, 0, 1f) == 0) {
            Log.w("Cycle", "Metronome click could not be played")
        }
    }

    private fun onCycleCompleted() {
        completedCycles.value++
        sessionCycles.value++
        val syllablesThisCycle = playbackCycle.syllableCount
        playbackCycle.reset()
        data.value.lifetimeCycles++
        data.value.lifetimeSyllables += syllablesThisCycle
        data.value.activeSession?.let { session ->
            val now = System.currentTimeMillis()
            data.value = data.value.copy(
                activeSession = session.copy(cycles = session.cycles + 1, syllables = session.syllables + syllablesThisCycle, bpm = activeBpm(), endedAt = now),
                dailyPractice = addDailyPractice(data.value.dailyPractice, practiceDay(now), session.exerciseName, cycles = 1),
                hourlyPractice = addHourlyPractice(data.value.hourlyPractice, practiceHour(now), session.exerciseName, cycles = 1)
            )
        }
        applied.value?.let { ex ->
            val st = data.value.byExercise.getOrPut(ex.name) { ExerciseStats(lastBpm = activeBpm()) }
            st.cycles++
            st.syllables += syllablesThisCycle
            st.lastBpm = activeBpm()

            val step = ex.steps.getOrNull(activeStepIndex.value) ?: return@let
            activeStepCycleCount.value++
            if (activeStepCycleCount.value >= step.cycles) {
                advanceExerciseStep()
            }
        }
        if (isPlaying.value) displayedCycle.value = completedCycles.value + 1
    }

    private fun advanceExerciseStep() {
        val ex = applied.value ?: return
        val next = nextExerciseStep(activeStepIndex.value, stepDirection, ex.steps.size, completedExerciseRuns.value, ex.repeat, ex.alternateDirection)
        if (next == null) {
            stopPlayback(preserveDisplay = true)
            return
        }
        activeStepCycleCount.value = 0
        stepDirection = next.direction
        activeStepIndex.value = next.index
        val step = ex.steps[next.index]
        stepPause.start(if (step.isPause) step.pauseBeats else 0)
        activePhraseSlot.value = -1
        if (next.completedRun) {
            completedExerciseRuns.value++
            if (ex.rampEnabled) playingExerciseBpm.value = nextRampBpm(playingExerciseBpm.value, ex.rampIncrement, ex.rampTarget)
        }
    }

    fun savePreset(): Boolean {
        val steps = draft.value.steps
        if (steps.isEmpty()) { builderStatus.value = "Cannot save an empty preset. Add at least one step first."; return false }
        if (missingExercisePhrases(Exercise("", draft.value.bpm, steps), data.value.phrases)) {
            builderStatus.value = "An exercise phrase is missing. Choose another phrase before saving."
            return false
        }
        val name = draft.value.name.trim().ifBlank { "Preset ${data.value.presets.size + 1}" }
        if (exerciseNameLength(name) > MAX_EXERCISE_NAME_LENGTH) {
            builderStatus.value = "Exercise names must be at most $MAX_EXERCISE_NAME_LENGTH characters."
            return false
        }
        exerciseName.value = name
        draft.value = draft.value.copy(name = name)
        val preset = Exercise(name, draft.value.bpm, steps.map { it.copy(phrase = it.phrase.toMutableList()) }, draft.value.rampEnabled, draft.value.rampIncrement, draft.value.rampTarget, draft.value.alternateDirection, draft.value.repeat)
        val presets = data.value.presets.toMutableList()
        val index = presets.indexOfFirst { it.name == name }
        if (index >= 0) presets[index] = preset else presets.add(preset)
        data.value = data.value.copy(presets = presets)
        saveData()
        resetDraft()
        builderStatus.value = "Saved preset \"$name\"."
        return true
    }

    fun loadPreset(preset: Exercise) {
        loadedPresetName = preset.name
        draft.value = ExerciseDraft(preset.name, preset.bpm, preset.steps.map { it.copy(phrase = it.phrase.toMutableList()) }.toMutableList(), preset.rampEnabled, preset.rampIncrement, preset.rampTarget, preset.alternateDirection, preset.repeat)
        exerciseName.value = preset.name
        exerciseBpm.value = preset.bpm
        hasUnappliedChanges.value = true
        builderStatus.value = "Loaded \"${preset.name}\" into builder. Save changes to the preset before selecting it."
    }

    fun resetDraft() {
        val empty = ExerciseDraft()
        draft.value = empty
        exerciseName.value = empty.name
        exerciseBpm.value = empty.bpm
        hasUnappliedChanges.value = false
        loadedPresetName = null
        builderStatus.value = ""
    }

    fun deletePreset(name: String) {
        val presets = data.value.presets.toMutableList()
        presets.removeAll { it.name == name }
        data.value = data.value.copy(presets = presets)
        if (loadedPresetName == name) {
            resetDraft()
        }
        saveData()
        builderStatus.value = "Deleted preset \"$name\"."
    }

    fun exportJson(): String = encodeData()

    fun importJson(json: String): Boolean {
        if (isPlaying.value) {
            status.value = "Stop playback before importing a backup."
            return false
        }
        return try {
            recoverInterruptedSession(decodeData(json)).also { data.value = it; saveData(); status.value = "Imported backup successfully." }
            true
        } catch (_: Exception) { false }
    }

    fun clearDraftChanged() { hasUnappliedChanges.value = false }

    private fun loadData(uid: String?): PersistentData {
        val json = prefs.getString(storageKey(uid), null) ?: return PersistentData()
        return try { decodeData(json) } catch (error: Exception) {
            Log.e("CycleSync", "Unable to load stored practice data", error)
            throw IllegalStateException("Could not read stored practice data.", error)
        }
    }

    private fun encodeSession(session: PracticeSession): JSONObject =
        JSONObject().put("id", session.id).put("startedAt", session.startedAt)
            .put("exerciseName", session.exerciseName ?: JSONObject.NULL)
            .put("bpm", session.bpm).put("seconds", session.seconds)
            .put("cycles", session.cycles).put("syllables", session.syllables)
            .put("endedAt", session.endedAt ?: JSONObject.NULL)

    private fun decodeSession(json: JSONObject): PracticeSession =
        PracticeSession(
            id = json.getString("id"),
            startedAt = json.getLong("startedAt"),
            exerciseName = if (json.isNull("exerciseName")) null else json.getString("exerciseName"),
            bpm = json.getInt("bpm"),
            seconds = json.getLong("seconds"),
            cycles = json.getLong("cycles"),
            syllables = json.getLong("syllables"),
            endedAt = if (json.isNull("endedAt")) null else json.getLong("endedAt")
        )

    private fun saveData() {
        val current = data.value
        val snapshot = current.copy(
            presets = current.presets.map { exercise ->
                exercise.copy(steps = exercise.steps.map { it.copy(phrase = it.phrase.toMutableList()) })
            }.toMutableList(),
            byExercise = current.byExercise.mapValues { it.value.copy() }.toMutableMap()
        )
        val key = storageKey(accountId)
        snapshotWriter.submit(
            encode = { encodeData(snapshot) },
            write = {
                prefs.edit().putString(key, it).apply()
                StatsWidgetProvider.refresh(getApplication())
            }
        )
        if (!isPlaying.value) syncRequests.trySend(Unit)
    }

    private fun encodeData(dataSnapshot: PersistentData = data.value): String {
        val root = JSONObject()
        root.put("lifetimeCycles", dataSnapshot.lifetimeCycles)
        root.put("lifetimeSyllables", dataSnapshot.lifetimeSyllables)
        root.put("lifetimeSeconds", dataSnapshot.lifetimeSeconds)
        val presets = JSONArray()
        for (ex in dataSnapshot.presets) {
            val eo = JSONObject().put("name", ex.name).put("bpm", ex.bpm).put("repeat", ex.repeat)
                .put("rampEnabled", ex.rampEnabled).put("rampIncrement", ex.rampIncrement).put("rampTarget", ex.rampTarget)
                .put("alternateDirection", ex.alternateDirection)
            val steps = JSONArray()
            ex.steps.forEach { step ->
                val so = JSONObject().put("cycles", step.cycles).put("pauseBeats", step.pauseBeats).put("isPause", step.isPause)
                    .put("speed", step.speed)
                step.phraseId?.let { so.put("phraseId", it) }
                val phrase = JSONArray(); step.phrase.forEach { phrase.put(it) }
                so.put("phrase", phrase); steps.put(so)
            }
            eo.put("steps", steps); presets.put(eo)
        }
        root.put("presets", presets)
        val stats = JSONObject()
        dataSnapshot.byExercise.forEach { (name, st) ->
            stats.put(name, JSONObject().put("cycles", st.cycles).put("seconds", st.seconds).put("syllables", st.syllables).put("lastBpm", st.lastBpm))
        }
        root.put("stats", stats)
        val wrapped = JSONObject().put("presets", presets).put("stats", JSONObject().put("lifetimeCycles", dataSnapshot.lifetimeCycles).put("lifetimeSyllables", dataSnapshot.lifetimeSyllables).put("lifetimeSeconds", dataSnapshot.lifetimeSeconds).put("byExercise", stats))
        val phrases = JSONArray()
        dataSnapshot.phrases.forEach { phrase ->
            val values = JSONArray()
            phrase.syllables.forEach { values.put(it) }
            phrases.put(JSONObject().put("id", phrase.id).put("name", phrase.name).put("syllables", values))
        }
        wrapped.put("phrases", phrases)
        val sessions = JSONArray()
        dataSnapshot.sessions.forEach { sessions.put(encodeSession(it)) }
        wrapped.put("sessions", sessions)
        dataSnapshot.activeSession?.let { wrapped.put("activeSession", encodeSession(it)) }
        val daily = JSONArray()
        dataSnapshot.dailyPractice.forEach { record ->
            daily.put(JSONObject().put("day", record.day).put("exerciseName", record.exerciseName ?: JSONObject.NULL).put("seconds", record.seconds).put("cycles", record.cycles))
        }
        wrapped.put("dailyPractice", daily)
        val hourly = JSONArray()
        dataSnapshot.hourlyPractice.forEach { record ->
            hourly.put(JSONObject().put("hour", record.hour).put("exerciseName", record.exerciseName ?: JSONObject.NULL).put("seconds", record.seconds).put("cycles", record.cycles))
        }
        wrapped.put("hourlyPractice", hourly)
        wrapped.put("dailyGoalMinutes", dataSnapshot.dailyGoalMinutes)
        return wrapped.toString(2)
    }

    private fun decodeData(json: String): PersistentData {
        val root = JSONObject(json)
        val result = PersistentData()
        val presetsJson = root.optJSONArray("presets") ?: JSONArray()
        for (i in 0 until presetsJson.length()) {
            val eo = presetsJson.getJSONObject(i)
            val steps = mutableListOf<ExerciseStep>()
            val stepsJson = eo.optJSONArray("steps") ?: JSONArray()
            for (j in 0 until stepsJson.length()) {
                val so = stepsJson.getJSONObject(j)
                val phraseJson = so.optJSONArray("phrase") ?: JSONArray()
                val phrase = mutableListOf<String>()
                for (k in 0 until phraseJson.length()) phrase.add(phraseJson.getString(k))
                val speed = so.optInt("speed", 1).let { if (it in listOf(1, 2, 4)) it else 1 }
                val isPause = so.optBoolean("isPause", false)
                steps.add(ExerciseStep(phrase, so.optInt("cycles", 1), so.optInt("pauseBeats", if (isPause) 1 else 0).coerceAtLeast(if (isPause) 1 else 0), speed, if (so.has("phraseId") && !so.isNull("phraseId")) so.getString("phraseId") else null, isPause))
            }
            val bpm = eo.optInt("bpm", 90).coerceIn(30, 300)
            result.presets.add(Exercise(eo.getString("name"), bpm, steps, eo.optBoolean("rampEnabled", false), eo.optInt("rampIncrement", 5).coerceIn(1, 50), eo.optInt("rampTarget", 120).coerceIn(bpm, 300), eo.optBoolean("alternateDirection", false), eo.optInt("repeat", 1).coerceIn(1, MAX_EXERCISE_RUNS)))
        }
        val stats = root.optJSONObject("stats") ?: JSONObject()
        result.lifetimeCycles = stats.optLong("lifetimeCycles", 0)
        result.lifetimeSyllables = stats.optLong("lifetimeSyllables", 0)
        result.lifetimeSeconds = stats.optLong("lifetimeSeconds", 0)
        val by = stats.optJSONObject("byExercise") ?: JSONObject()
        val names = by.keys()
        while (names.hasNext()) {
            val name = names.next(); val so = by.getJSONObject(name)
            result.byExercise[name] = ExerciseStats(so.optLong("cycles", 0), so.optLong("seconds", 0), so.optLong("syllables", 0), so.optInt("lastBpm", 90))
        }
        val sessions = root.optJSONArray("sessions") ?: JSONArray()
        val history = (0 until sessions.length()).map { decodeSession(sessions.getJSONObject(it)) }
        val active = root.optJSONObject("activeSession")?.let(::decodeSession)
        val daily = decodeDailyPractice(root)
        val hourlyJson = root.optJSONArray("hourlyPractice") ?: JSONArray()
        val hourly = (0 until hourlyJson.length()).map { index ->
            val record = hourlyJson.getJSONObject(index)
            HourlyPractice(record.getString("hour"), if (record.isNull("exerciseName")) null else record.getString("exerciseName"), record.getLong("seconds"), record.getLong("cycles"))
        }
        fun readPhrases(array: JSONArray): List<SavedPhrase> = (0 until array.length()).map { index ->
            val phrase = array.getJSONObject(index)
            val values = phrase.getJSONArray("syllables")
            SavedPhrase(phrase.getString("id"), phrase.getString("name"), (0 until values.length()).map { values.getString(it) })
        }
        val phrasesJson = root.optJSONArray("phrases")
        val collectionsJson = root.optJSONArray("phraseCollections") ?: JSONArray()
        val phrases = if (phrasesJson != null) readPhrases(phrasesJson) else
            (0 until collectionsJson.length()).flatMap { readPhrases(collectionsJson.getJSONObject(it).getJSONArray("phrases")) }
        return result.copy(sessions = history, activeSession = active, dailyPractice = daily, dailyGoalMinutes = decodeDailyGoal(root), hourlyPractice = hourly, phrases = phrases)
    }

    override fun onCleared() { appVisible = false; super.onCleared(); stop(); snapshotWriter.close(); soundPool.release() }
}
