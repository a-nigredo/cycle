package dev.donte.panlin.cycle

import android.os.Bundle
import android.app.DatePickerDialog
import android.content.Context
import android.content.res.Configuration
import android.media.AudioManager
import androidx.activity.compose.BackHandler
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.zIndex
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import java.util.Locale
import kotlin.math.roundToInt

private val Bg = Color(0xFF10131A)
private val Panel = Color(0xFF1A1F29)
private val Panel2 = Color(0xFF252C38)
private val Border = Color(0xFF3B4554)
private val TextWhite = Color(0xFFE9EDF5)
private val Muted = Color(0xFFBBC5D4)
private val Accent = Color(0xFF8FE5C1)
private val Primary = Color(0xFFFFB4AB)
private val Blue = Color(0xFFA8C9FF)
private val Yellow = Color(0xFFFFD98A)

class MainActivity : ComponentActivity() {
    private val cycleViewModel: CycleViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        volumeControlStream = AudioManager.STREAM_MUSIC
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        setContent { CycleTheme { CycleApp(cycleViewModel) } }
    }

    override fun onStart() {
        super.onStart()
        cycleViewModel.setAppVisible(true)
    }

    override fun onStop() {
        cycleViewModel.setAppVisible(false)
        super.onStop()
    }
}

@Composable
private fun CycleTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Bg,
            surface = Panel,
            onBackground = TextWhite,
            onSurface = TextWhite,
            primary = Accent,
            secondary = Blue,
            tertiary = Yellow,
            onPrimary = Color(0xFF003827),
            surfaceVariant = Panel2,
            onSurfaceVariant = Muted,
            outline = Border,
            outlineVariant = Border
        ),
    ) {
        CompositionLocalProvider(LocalContentColor provides TextWhite, content = content)
    }
}

@Composable
fun CycleApp(vm: CycleViewModel = viewModel()) {
    val context = LocalContext.current
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val account = remember { FirebaseAccount() }
    val scope = rememberCoroutineScope()
    var accountUser by remember { mutableStateOf(account.currentUser) }
    var accountBusy by remember { mutableStateOf(false) }
    var accountMessage by remember { mutableStateOf("") }
    val data by vm.data.collectAsStateWithLifecycle()
    val applied by vm.applied.collectAsStateWithLifecycle()
    val freePhrase by vm.freePhrase.collectAsStateWithLifecycle()
    val isPlaying by vm.isPlaying.collectAsStateWithLifecycle()
    val isCountIn by vm.isCountIn.collectAsStateWithLifecycle()
    val countInBeat by vm.countInBeat.collectAsStateWithLifecycle()
    val currentBeat by vm.currentBeat.collectAsStateWithLifecycle()
    val activeSlot by vm.activePhraseSlot.collectAsStateWithLifecycle()
    val activeStep by vm.activeStepIndex.collectAsStateWithLifecycle()
    val activeStepCycle by vm.activeStepCycleCount.collectAsStateWithLifecycle()
    val pauseProgress by vm.pauseProgress.collectAsStateWithLifecycle()
    val completedExerciseRuns by vm.completedExerciseRuns.collectAsStateWithLifecycle()
    val exerciseStarted by vm.exerciseStarted.collectAsStateWithLifecycle()
    val displayedCycle by vm.displayedCycle.collectAsStateWithLifecycle()
    val generalBpm by vm.generalBpm.collectAsStateWithLifecycle()
    val playingExerciseBpm by vm.playingExerciseBpm.collectAsStateWithLifecycle()
    val speed by vm.speed.collectAsStateWithLifecycle()
    val currentStep = applied?.steps?.getOrNull(activeStep)
    val clickVolume by vm.clickVolume.collectAsStateWithLifecycle()
    val metronomeSound by vm.metronomeSound.collectAsStateWithLifecycle()
    val availableSounds by vm.availableSounds.collectAsStateWithLifecycle()
    val useCountIn by vm.useCountIn.collectAsStateWithLifecycle()
    val status by vm.status.collectAsStateWithLifecycle()
    val syncError by vm.syncError.collectAsStateWithLifecycle()
    val manualSyncing by vm.manualSyncing.collectAsStateWithLifecycle()

    var editingExercise by rememberSaveable { mutableStateOf(false) }
    var viewingStatistics by rememberSaveable { mutableStateOf(false) }
    var managingPhrases by rememberSaveable { mutableStateOf(false) }
    var compactView by rememberSaveable { mutableStateOf(false) }
    var showingInfo by rememberSaveable { mutableStateOf(false) }
    var savedExercisesMenu by remember { mutableStateOf(false) }
    var speedMenu by remember { mutableStateOf(false) }
    var volumeMenu by remember { mutableStateOf(false) }
    BackHandler(enabled = editingExercise) { editingExercise = false }
    BackHandler(enabled = viewingStatistics) { viewingStatistics = false }
    BackHandler(enabled = compactView && !editingExercise && !viewingStatistics && !managingPhrases) { compactView = false }
    BackHandler(enabled = managingPhrases) { managingPhrases = false }

    if (showingInfo) {
        AlertDialog(
            onDismissRequest = { showingInfo = false },
            title = { Text("Adi tala") },
            text = {
                Text(
                    "Adi tala is an eight-beat cycle in three parts: a four-beat laghu, then two two-beat drutams (4 + 2 + 2).\n\n" +
                            "Hand gestures\n" +
                            "• Beat 1: clap\n" +
                            "• Beats 2–4: count little, ring and middle fingers\n" +
                            "• Beat 5: clap\n" +
                            "• Beat 6: wave (palm up)\n" +
                            "• Beat 7: clap\n" +
                            "• Beat 8: wave (palm up)\n\n" +
                            "In this app\n" +
                            "• Beats are shown as two groups of four, accented on beats 1 and 5.\n" +
                            "• The optional count-in is four beats.\n" +
                            "• Speed sets syllables per beat: 1x, 2x or 4x. The click stays on the beat.",
                    modifier = Modifier.verticalScroll(rememberScrollState())
                )
            },
            confirmButton = { TextButton(onClick = { showingInfo = false }) { Text("Close") } }
        )
    }

    if (editingExercise) {
        ExerciseEditor(vm, onBack = { editingExercise = false })
        return
    }
    if (viewingStatistics) {
        StatisticsScreen(
            data,
            onGoalChange = vm::setDailyGoal,
            onBack = { viewingStatistics = false })
        return
    }
    if (managingPhrases) {
        val builderStatus by vm.builderStatus.collectAsStateWithLifecycle()
        PhraseLibraryEditor(vm, data.phrases, builderStatus) { managingPhrases = false }
        return
    }

    Box(Modifier.fillMaxSize().background(Bg).safeDrawingPadding().imePadding()) {
        if (manualSyncing) {
            Box(
                Modifier.fillMaxSize().zIndex(10f).background(Color(0x99000000))
                    .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } },
                contentAlignment = Alignment.Center
            ) { CircularProgressIndicator(color = Accent) }
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(14.dp, 20.dp, 14.dp, 40.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            val startStop: @Composable (Modifier) -> Unit = { modifier ->
                FilledIconButton(
                    onClick = { if (isPlaying) vm.stop() else vm.start() },
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (isPlaying) Primary else Accent,
                        contentColor = if (isPlaying) Color(0xFF690005) else Color(0xFF003827)
                    ),
                    modifier = modifier
                ) {
                    Icon(
                        painterResource(if (isPlaying) R.drawable.ic_stop else R.drawable.ic_play),
                        contentDescription = if (isPlaying) "Stop" else "Start"
                    )
                }
            }
            Row(
                modifier = if (compactView) Modifier.fillMaxWidth()
                    else Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(
                    8.dp, if (compactView) Alignment.End else Alignment.Start
                )
            ) {
                if (compactView) {
                    Box(Modifier.weight(1f)) {
                        Surface(shape = RoundedCornerShape(50), color = if (applied == null) Panel2 else Accent) {
                            Text(
                                applied?.name ?: "Free Practice",
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                color = if (applied == null) TextWhite else Color(0xFF003827),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                } else {
                    OutlinedIconButton(onClick = { editingExercise = true }, modifier = Modifier.size(36.dp)) {
                        Icon(
                            painterResource(android.R.drawable.ic_menu_edit),
                            contentDescription = "Exercise Builder",
                            tint = Accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    OutlinedIconButton(onClick = { managingPhrases = true }, modifier = Modifier.size(36.dp)) {
                        Icon(
                            painterResource(R.drawable.ic_phrases),
                            contentDescription = "Phrases",
                            tint = Accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    OutlinedIconButton(onClick = { viewingStatistics = true }, modifier = Modifier.size(36.dp)) {
                        Icon(
                            painterResource(R.drawable.ic_statistics),
                            contentDescription = "Practice statistics",
                            tint = Accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                if (compactView) {
                    startStop(Modifier.size(36.dp))
                }
                Box {
                    OutlinedIconButton(onClick = { volumeMenu = true }, modifier = Modifier.size(36.dp)) {
                        Icon(
                            painterResource(R.drawable.ic_volume),
                            contentDescription = "Metronome volume",
                            tint = Accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    DropdownMenu(expanded = volumeMenu, onDismissRequest = { volumeMenu = false }) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedIconButton(
                                onClick = { vm.setClickVolume(clickVolume - 10) },
                                enabled = clickVolume > 0,
                                modifier = Modifier.semantics { contentDescription = "Decrease metronome volume" }
                            ) { Text("−") }
                            Text("$clickVolume%", modifier = Modifier.width(48.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            OutlinedIconButton(
                                onClick = { vm.setClickVolume(clickVolume + 10) },
                                enabled = clickVolume < 100,
                                modifier = Modifier.semantics { contentDescription = "Increase metronome volume" }
                            ) { Text("+") }
                        }
                        HorizontalDivider(Modifier.padding(vertical = 8.dp))
                        Text("Metronome sound", modifier = Modifier.padding(horizontal = 16.dp), color = Muted)
                        MetronomeSound.entries.forEach { sound ->
                            DropdownMenuItem(
                                text = { Text(sound.label) },
                                leadingIcon = {
                                    RadioButton(selected = metronomeSound == sound, onClick = null)
                                },
                                enabled = sound in availableSounds,
                                onClick = { vm.setMetronomeSound(sound) }
                            )
                        }
                    }
                }
                OutlinedIconButton(
                    onClick = { compactView = !compactView },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        painterResource(if (compactView) R.drawable.ic_full_view else R.drawable.ic_compact_view),
                        contentDescription = if (compactView) "Full view" else "Compact view",
                        tint = Accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
                if (!compactView) {
                    OutlinedIconButton(
                        onClick = vm::requestSync,
                        enabled = accountUser != null && !isPlaying,
                        modifier = Modifier.semantics {
                            contentDescription = "Sync practice data"
                        }
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_sync),
                            contentDescription = null,
                            tint = Accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    OutlinedIconButton(onClick = vm::exitExerciseMode, modifier = Modifier.size(36.dp)) {
                        Icon(
                            painterResource(android.R.drawable.ic_menu_revert),
                            contentDescription = "Reset to free practice",
                            tint = Accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    OutlinedIconButton(onClick = { showingInfo = true }, modifier = Modifier.size(36.dp)) {
                        Icon(
                            painterResource(android.R.drawable.ic_dialog_info),
                            contentDescription = "About Adi tala",
                            tint = Accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                if (compactView && applied != null) {
                    Text(
                        "$playingExerciseBpm BPM",
                        color = Muted,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                }
            }
            if (!editingExercise) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = Panel)
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        val display: @Composable () -> Unit = {
                            Column {
                                val displayPhrase =
                                    if (applied != null && applied!!.steps.isNotEmpty()) applied!!.steps.getOrNull(
                                        activeStep
                                    )?.phrase ?: freePhrase else freePhrase
                                if (currentStep?.isPause == true) {
                                    Text("Pause", color = Yellow, style = MaterialTheme.typography.titleLarge, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                } else {
                                    PhraseTiles(displayPhrase, activeSlot, landscape)
                                }

                                if (applied != null && !compactView) {
                                    Spacer(Modifier.height(12.dp))
                                    Surface(
                                        Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(16.dp),
                                        color = Panel2
                                    ) {
                                        Column(
                                            Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.Top
                                            ) {
                                                val step = applied!!.steps.getOrNull(activeStep)
                                                Text(
                                                    "Step ${if (!exerciseStarted) 0 else activeStep + 1} / ${applied!!.steps.size} • " + if (step?.isPause == true) "Pause ${step.pauseBeats} beats • Run ${if (!exerciseStarted) 0 else completedExerciseRuns + 1} / ${applied!!.repeat}" else "Cycle ${
                                                        if (!exerciseStarted) 0 else if (step == null) 1 else (activeStepCycle + 1).coerceAtMost(
                                                            step.cycles
                                                        )
                                                    } / ${step?.cycles ?: 1} • Run ${if (!exerciseStarted) 0 else completedExerciseRuns + 1} / ${applied!!.repeat}",
                                                    color = Accent,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Text(
                                                    if (step?.isPause == true) "$playingExerciseBpm BPM" else "${step?.speed ?: 1}x • $playingExerciseBpm BPM",
                                                    color = Muted,
                                                    fontSize = 12.sp,
                                                    maxLines = 1
                                                )
                                            }
                                            NextPhrase(vm.nextStep())
                                        }
                                    }
                                }
                                if (compactView && applied != null) {
                                    Spacer(Modifier.height(12.dp))
                                    val nextStep = vm.nextStep()
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("NEXT:", color = Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        if (nextStep == null) {
                                            Text("Finish", color = Muted, fontSize = 14.sp)
                                        } else {
                                            if (nextStep.isPause) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.semantics(mergeDescendants = true) {
                                                        contentDescription = "Pause ${nextStep.pauseBeats} beats"
                                                    }
                                                ) {
                                                    Icon(
                                                        painterResource(R.drawable.ic_pause),
                                                        contentDescription = null,
                                                        tint = Muted,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Text("${nextStep.pauseBeats}", color = Muted, fontSize = 12.sp)
                                                }
                                                Text("beats", color = Muted, fontSize = 12.sp)
                                            } else {
                                                PhraseTiles(nextStep.phrase, activeSlot = -1, landscape = landscape, small = true, modifier = Modifier.weight(1f))
                                                Text("${nextStep.speed}x", color = Muted, fontSize = 12.sp)
                                            }
                                        }
                                    }
                                }

                                Spacer(Modifier.height(8.dp))
                                if (isCountIn) {
                                    Text(
                                        "Count-In: ${countInBeat + 1} / 4",
                                        color = Yellow,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.fillMaxWidth(),
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                    )
                                    Spacer(Modifier.height(4.dp))
                                } else if (pauseProgress != null) {
                                    Text(
                                        "Pause: ${pauseProgress!!.beat} / ${pauseProgress!!.total} beats",
                                        color = Yellow,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.fillMaxWidth(),
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                    )
                                    Spacer(Modifier.height(4.dp))
                                }
                                Column(
                                    Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        repeat(BEATS_PER_CYCLE) { beat ->
                                            val active = !isCountIn && pauseProgress == null && currentBeat == beat
                                            val countActive = (isCountIn && countInBeat == beat) ||
                                                (pauseProgress != null && currentBeat == beat)
                                            val primary = isAccentedBeat(beat)
                                            Box(
                                                Modifier.weight(1f),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Surface(
                                                    modifier = (if (compactView) {
                                                        Modifier.size(if (landscape) 40.dp else 32.dp)
                                                    } else {
                                                        Modifier.sizeIn(maxWidth = if (landscape) 52.dp else 36.dp)
                                                            .fillMaxWidth()
                                                            .aspectRatio(1f)
                                                    })
                                                        .alpha(if (isCountIn && beat >= BEATS_PER_GROUP) 0.35f else 1f),
                                                    shape = CircleShape,
                                                    color = when {
                                                        countActive -> Yellow; active && primary -> Primary; active -> Accent; else -> Panel2
                                                    },
                                                    border = BorderStroke(
                                                        1.dp,
                                                        if (primary) Primary.copy(alpha = 0.8f) else Border
                                                    )
                                                ) {
                                                    Box(
                                                        Modifier.fillMaxSize(),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            "${beat + 1}",
                                                            color = if (countActive || active) Color.Black else TextWhite,
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = if (compactView && landscape) 14.sp else if (landscape && !compactView) 16.sp else 12.sp
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    val currentStep = applied?.steps?.getOrNull(activeStep)
                                    val cycleLabel = if (compactView && currentStep?.isPause == true) {
                                        "Pause ${pauseProgress?.beat ?: 0} / ${currentStep.pauseBeats}"
                                    } else if (compactView && currentStep != null) {
                                        val cycle = if (exerciseStarted) {
                                            (activeStepCycle.toLong() + 1).coerceAtMost(currentStep.cycles.toLong())
                                        } else {
                                            0L
                                        }
                                        "Cycle $cycle of ${currentStep.cycles}"
                                    } else {
                                        "Cycle $displayedCycle"
                                    }
                                    if (compactView) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                                CompactCycleCounter(cycleLabel)
                                            }
                                            applied?.let { exercise ->
                                                val progress = exerciseCycleProgress(
                                                    exercise, activeStep, activeStepCycle,
                                                    completedExerciseRuns, exerciseStarted
                                                )
                                                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                                                    CompactCycleCounter("Total ${progress.current} / ${progress.total}")
                                                }
                                            }
                                        }
                                    } else {
                                        Text(
                                            cycleLabel,
                                            modifier = Modifier.fillMaxWidth(),
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                            color = TextWhite,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                        val controls: @Composable () -> Unit = {
                            Column(
                                Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(
                                        4.dp,
                                        Alignment.CenterHorizontally
                                    ),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    startStop(Modifier.size(56.dp))
                                    BpmControls(
                                        generalBpm,
                                        { vm.generalBpm.value },
                                        vm::setGeneralBpm,
                                        adjustmentEnabled = applied == null
                                    )
                                    FilledIconToggleButton(
                                        checked = useCountIn,
                                        onCheckedChange = vm::setCountIn,
                                        colors = IconButtonDefaults.filledIconToggleButtonColors(
                                            containerColor = Panel2,
                                            contentColor = Muted,
                                            checkedContainerColor = Accent,
                                            checkedContentColor = Color(0xFF003827)
                                        )
                                    ) {
                                        Icon(
                                            painterResource(R.drawable.ic_count_in),
                                            contentDescription = "4-beat count-in"
                                        )
                                    }
                                }
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(Modifier.weight(1f)) {
                                        OutlinedButton(
                                            onClick = { speedMenu = true },
                                            enabled = applied == null,
                                            modifier = Modifier.fillMaxWidth(),
                                            contentPadding = PaddingValues(horizontal = 12.dp)
                                        ) {
                                            val label = when (currentStep?.speed ?: speed) {
                                                2 -> "2nd (2x)"; 4 -> "3rd (4x)"; else -> "1st (1x)"
                                            }
                                            Text("Speed: $label", maxLines = 1)
                                            Icon(
                                                painterResource(android.R.drawable.arrow_down_float),
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = speedMenu,
                                            onDismissRequest = { speedMenu = false }) {
                                            listOf(
                                                1 to "1st (1x)",
                                                2 to "2nd (2x)",
                                                4 to "3rd (4x)"
                                            ).forEach { (value, label) ->
                                                DropdownMenuItem(
                                                    text = { Text(label) },
                                                    onClick = {
                                                        vm.setSpeed(value); speedMenu = false
                                                    })
                                            }
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = vm::randomizeCurrent,
                                        contentPadding = PaddingValues(horizontal = 12.dp)
                                    ) { Text("Randomize") }
                                }
                                if (applied != null) {
                                    RepeatField(
                                        applied!!.repeat,
                                        vm::setAppliedRepeat,
                                        enabled = !isPlaying,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                Box(Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = { savedExercisesMenu = true },
                                        enabled = data.presets.isNotEmpty(),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Exercises")
                                    }
                                    DropdownMenu(
                                        expanded = savedExercisesMenu,
                                        onDismissRequest = { savedExercisesMenu = false }) {
                                        data.presets.forEach { preset ->
                                            DropdownMenuItem(
                                                text = { Text("${preset.name} (${preset.bpm} BPM)") },
                                                onClick = {
                                                    vm.applyPreset(preset); savedExercisesMenu =
                                                    false
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        display()
                        if (!compactView) {
                            Spacer(Modifier.height(14.dp))
                            HorizontalDivider(color = Border)
                            Spacer(Modifier.height(12.dp))
                            controls()
                        }
                    }
                }
                if (status.isNotEmpty()) Text(
                    status,
                    color = Muted,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            if (compactView) {
                syncError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (!editingExercise && !compactView) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = Panel)
                ) {
                    Column(
                        Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        syncError?.let {
                            Text(
                                it,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (accountUser == null) {
                            OutlinedButton(enabled = !accountBusy, onClick = {
                                accountBusy = true
                                scope.launch {
                                    try {
                                        account.signIn(context)
                                        accountUser = account.currentUser
                                        vm.switchAccount(account.currentUser?.uid)
                                        accountMessage = ""
                                    } catch (error: CancellationException) {
                                        throw error
                                    } catch (error: Exception) {
                                        accountMessage =
                                            "Google sign-in failed: ${error.localizedMessage ?: error.javaClass.simpleName}"
                                    } finally {
                                        accountBusy = false
                                    }
                                }
                            }) { Text("Sign in with Google") }
                        } else {
                            Text(
                                "Signed in as ${accountUser?.email ?: accountUser?.displayName ?: "Google user"}",
                                color = Muted
                            )
                            OutlinedButton(enabled = !accountBusy, onClick = {
                                accountBusy = true
                                scope.launch {
                                    try {
                                        vm.stop()
                                        account.signOut(context)
                                        accountMessage = ""
                                    } catch (error: CancellationException) {
                                        throw error
                                    } catch (error: Exception) {
                                        accountMessage =
                                            "Signed out, but could not clear Google credentials: ${error.localizedMessage ?: error.javaClass.simpleName}"
                                    } finally {
                                        accountUser = account.currentUser
                                        if (accountUser == null) vm.switchAccount(null)
                                        accountBusy = false
                                    }
                                }
                            }) { Text("Sign out") }
                        }
                        if (accountMessage.isNotEmpty()) Text(
                            accountMessage,
                            color = Muted,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PhraseTiles(
    phrase: List<String>,
    activeSlot: Int,
    landscape: Boolean,
    small: Boolean = false,
    modifier: Modifier = Modifier
) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(if (small) 4.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        phrase.forEachIndexed { index, syllable ->
            val (pos, hand) = handInfo(syllable)
            Surface(
                shape = RoundedCornerShape(if (small) 10.dp else 16.dp),
                color = if (activeSlot == index) Color(0xFF30463F) else Panel2,
                border = BorderStroke(1.dp, if (activeSlot == index) Accent else Border),
                modifier = Modifier.weight(1f).height(if (small) 42.dp else if (landscape) 80.dp else 64.dp)
            ) {
                Box(Modifier.fillMaxSize()) {
                    Text(
                        syllable,
                        modifier = Modifier.align(Alignment.Center),
                        color = TextWhite,
                        fontSize = if (small) 12.sp else if (landscape) 22.sp else 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Text(
                        hand,
                        modifier = Modifier.align(if (pos == "top") Alignment.TopEnd else Alignment.BottomEnd)
                            .padding(horizontal = if (small) 2.dp else 4.dp),
                        color = if (pos == "top") Yellow else Blue,
                        fontSize = if (small) 8.sp else 11.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactCycleCounter(label: String) {
    Surface(
        shape = RoundedCornerShape(50),
        color = Accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, Accent.copy(alpha = 0.6f))
    ) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
            color = Accent,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp
        )
    }
}

@Composable
private fun NextPhrase(next: ExerciseStep?) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text("NEXT:", color = Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        if (next == null) {
            Text("Finish", color = Muted, fontSize = 16.sp)
        } else if (next.isPause) {
            Text("Pause ${next.pauseBeats} beats", color = TextWhite, fontSize = 16.sp)
        } else {
            next.phrase.forEach {
                Text(it, color = TextWhite, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            Text("${next.speed}x", color = Muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun RowScope.BpmControls(
    bpm: Int,
    currentBpm: () -> Int,
    onBpmChange: (Int) -> Unit,
    adjustmentEnabled: Boolean = true
) {
    val focusManager = LocalFocusManager.current
    OutlinedIconButton(
        onClick = { focusManager.clearFocus(); onBpmChange(currentBpm() - 1) },
        enabled = adjustmentEnabled && bpm > 30,
        modifier = Modifier.semantics { contentDescription = "Decrease BPM" }
    ) { Text("−") }
    BpmField(bpm, onBpmChange, "BPM", Modifier.weight(1f, fill = false).widthIn(max = 120.dp))
    OutlinedIconButton(
        onClick = { focusManager.clearFocus(); onBpmChange(currentBpm() + 1) },
        enabled = adjustmentEnabled && bpm < 300,
        modifier = Modifier.semantics { contentDescription = "Increase BPM" }
    ) { Text("+") }
}

@Composable
private fun BpmField(
    bpm: Int,
    onBpmChange: (Int) -> Unit,
    label: String,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    var text by rememberSaveable { mutableStateOf(bpm.toString()) }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(bpm, focused) {
        if (!focused) text = bpm.toString()
    }
    OutlinedTextField(
        value = text,
        onValueChange = { value ->
            if (value.length <= 3 && value.all { it in '0'..'9' }) {
                text = value
                value.toIntOrNull()?.takeIf { it in 30..300 }?.let(onBpmChange)
            }
        },
        label = { Text(label) },
        isError = focused && text.toIntOrNull()?.let { it !in 30..300 } != false,
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        modifier = modifier.onFocusChanged { state ->
            if (focused && !state.isFocused) {
                val value = text.toIntOrNull()
                if (value != null) onBpmChange(value.coerceIn(30, 300))
                text = (value?.coerceIn(30, 300) ?: bpm).toString()
            }
            focused = state.isFocused
        },
        singleLine = true,
        shape = RoundedCornerShape(16.dp)
    )
}

@Composable
private fun PauseBeatsField(beats: Int, onBeatsChange: (Int) -> Unit) {
    val focusManager = LocalFocusManager.current
    var text by rememberSaveable { mutableStateOf(beats.toString()) }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(beats, focused) {
        if (!focused) text = beats.toString()
    }
    OutlinedTextField(
        value = text,
        onValueChange = { value ->
            if (value.length <= 10 && value.all { it in '0'..'9' }) {
                text = value
                value.toIntOrNull()?.takeIf { it > 0 }?.let(onBeatsChange)
            }
        },
        label = { Text("Beats") },
        isError = focused && (text.toIntOrNull() ?: 0) < 1,
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        modifier = Modifier.width(100.dp).onFocusChanged { state ->
            if (focused && !state.isFocused) text = beats.toString()
            focused = state.isFocused
        },
        singleLine = true,
        shape = RoundedCornerShape(16.dp)
    )
}

@Composable
private fun RepeatField(repeat: Int, onRepeatChange: (Int) -> Unit, enabled: Boolean = true, modifier: Modifier = Modifier) {
    val focusManager = LocalFocusManager.current
    var text by rememberSaveable { mutableStateOf(repeat.toString()) }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(repeat, focused) {
        if (!focused) text = repeat.toString()
    }
    OutlinedTextField(
        value = text,
        onValueChange = { value ->
            if (value.length <= 3 && value.all { it in '0'..'9' }) {
                text = value
                value.toIntOrNull()?.takeIf { it in 1..MAX_EXERCISE_RUNS }?.let(onRepeatChange)
            }
        },
        enabled = enabled,
        label = { Text("Repeat (total runs)") },
        supportingText = { Text("1–$MAX_EXERCISE_RUNS complete runs") },
        isError = focused && text.toIntOrNull()?.let { it !in 1..MAX_EXERCISE_RUNS } != false,
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        modifier = modifier.onFocusChanged { state ->
            if (focused && !state.isFocused) {
                val value = text.toIntOrNull()?.coerceIn(1, MAX_EXERCISE_RUNS)
                if (value != null) onRepeatChange(value)
                text = (value ?: repeat).toString()
            }
            focused = state.isFocused
        },
        singleLine = true,
        shape = RoundedCornerShape(16.dp)
    )
}

@Composable
private fun StatisticsScreen(
    data: PersistentData,
    onGoalChange: (Int) -> Unit,
    onBack: () -> Unit
) {
    val days = data.dailyPractice.groupBy { it.day }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30000)
            now = System.currentTimeMillis()
        }
    }
    val today = practiceDay(now)
    val todaySeconds = days[today]?.sumOf { it.seconds } ?: 0L
    val streak = currentPracticeStreak(data.dailyPractice, data.dailyGoalMinutes, now)
    val context = LocalContext.current
    var selectedDay by rememberSaveable { mutableStateOf(practiceDay(System.currentTimeMillis())) }
    var rangeStart by rememberSaveable { mutableStateOf(practiceDay(System.currentTimeMillis())) }
    var rangeEnd by rememberSaveable { mutableStateOf(practiceDay(System.currentTimeMillis())) }
    var selectedPeriod by rememberSaveable { mutableStateOf("Day") }
    val selectedRange = when (selectedPeriod) {
        "Day" -> practiceRange(data, selectedDay, selectedDay)
        "Week" -> practicePeriod(data, selectedDay, week = true)
        "Month" -> practicePeriod(data, selectedDay, week = false)
        else -> if (rangeStart <= rangeEnd) practiceRange(data, rangeStart, rangeEnd) else null
    }
    val exerciseStats =
        selectedRange?.let { exerciseStatisticsForRange(data, it.start, it.end) }.orEmpty()
    val longestStreak = longestPracticeStreak(data.dailyPractice, data.dailyGoalMinutes)
    val chartWeek = practicePeriod(data, selectedDay, week = true)
    val chartMonth = practicePeriod(data, selectedDay, week = false)
    var goalText by rememberSaveable(data.dailyGoalMinutes) { mutableStateOf(data.dailyGoalMinutes.toString()) }
    val goal = goalText.toIntOrNull()
    Column(
        Modifier.fillMaxSize().background(Bg).safeDrawingPadding().imePadding()
            .padding(horizontal = 14.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            OutlinedButton(onClick = onBack) { Text("Back") }
            Text(
                "Practice statistics",
                color = TextWhite,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }
        LazyColumn(
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Panel)
                ) {
                    Column(
                        Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "Period",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("Day", "Week", "Month", "Custom").forEach { period ->
                                FilterChip(
                                    selected = selectedPeriod == period,
                                    onClick = { selectedPeriod = period },
                                    label = { Text(period) })
                            }
                        }
                        if (selectedPeriod == "Custom") {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        showDatePicker(
                                            context,
                                            rangeStart
                                        ) { rangeStart = it }
                                    },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 4.dp)
                                ) { Text("From $rangeStart", maxLines = 1) }
                                OutlinedButton(
                                    onClick = {
                                        showDatePicker(
                                            context,
                                            rangeEnd
                                        ) { rangeEnd = it }
                                    },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 4.dp)
                                ) { Text("To $rangeEnd", maxLines = 1) }
                            }
                        } else {
                            OutlinedButton(
                                onClick = {
                                    showDatePicker(
                                        context,
                                        selectedDay
                                    ) { selectedDay = it }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Choose date: $selectedDay") }
                        }
                        if (selectedRange == null) {
                            Text(
                                "Start date must not be after end date.",
                                color = MaterialTheme.colorScheme.error
                            )
                        } else {
                            Text(
                                if (selectedRange.start == selectedRange.end) selectedRange.start else "${selectedRange.start} – ${selectedRange.end}",
                                color = Muted,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
            if (selectedRange != null) {
                item {
                    Card(
                        Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Panel)
                    ) {
                        Column(
                            Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                "Summary",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StatisticsMetric(
                                    "Practice time",
                                    formatDuration(selectedRange.seconds),
                                    Modifier.weight(1f)
                                )
                                StatisticsMetric(
                                    "Cycles",
                                    selectedRange.cycles.toString(),
                                    Modifier.weight(1f)
                                )
                            }
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StatisticsMetric(
                                    "Days practiced",
                                    "${selectedRange.daysPracticed} / ${selectedRange.days}",
                                    Modifier.weight(1f)
                                )
                                StatisticsMetric(
                                    "Goals met",
                                    selectedRange.goalsMet.toString(),
                                    Modifier.weight(1f)
                                )
                            }
                            Text(
                                "Daily average: ${formatDuration(selectedRange.averageDailySeconds)} · ${selectedRange.days} calendar days",
                                color = Muted,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                "Completed sessions: ${selectedRange.sessionCount} · Average: ${
                                    selectedRange.averageSessionSeconds?.let(
                                        ::formatDuration
                                    ) ?: "–"
                                }", color = Muted, style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
                item {
                    PracticeHistoryCard(
                        week = chartWeek,
                        month = chartMonth,
                        records = data.dailyPractice,
                        goalMinutes = data.dailyGoalMinutes,
                        onSelectDay = { selectedDay = it; selectedPeriod = "Day" }
                    )
                }
                item {
                    Card(
                        Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Panel)
                    ) {
                        Column(
                            Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                "By exercise",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            if (exerciseStats.isEmpty()) Text(
                                "No practice recorded for this period.",
                                color = Muted
                            )
                            exerciseStats.forEachIndexed { index, stats ->
                                if (index > 0) HorizontalDivider(color = Border)
                                Text(
                                    stats.exerciseName ?: "Free Practice",
                                    color = TextWhite,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "${formatDuration(stats.seconds)} · ${stats.cycles} cycles · ${stats.daysPracticed} days",
                                    color = Accent
                                )
                                Text(
                                    "${stats.sessionCount} completed sessions · Average: ${
                                        stats.averageSessionSeconds?.let(
                                            ::formatDuration
                                        ) ?: "–"
                                    }", color = Muted, style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
            item {
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Panel)
                ) {
                    Column(
                        Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "Today's goal",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "${formatDuration(todaySeconds)} / ${formatDuration(data.dailyGoalMinutes * 60L)}",
                            color = Accent
                        )
                        LinearProgressIndicator(progress = {
                            (todaySeconds.toFloat() / (data.dailyGoalMinutes * 60)).coerceIn(
                                0f,
                                1f
                            )
                        }, modifier = Modifier.fillMaxWidth())
                        Text(
                            "Current streak: $streak days · Best: $longestStreak days",
                            color = TextWhite
                        )
                        Text(
                            "Streaks and goals met use your current goal, including for past days.",
                            color = Muted,
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = goalText,
                                onValueChange = { goalText = it },
                                label = { Text("Goal (minutes)") },
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                    keyboardType = KeyboardType.Number
                                ),
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                isError = goalText.isNotEmpty() && (goal == null || goal !in 1..1440)
                            )
                            Button(
                                onClick = { goal?.let(onGoalChange) },
                                enabled = goal != null && goal in 1..1440
                            ) { Text("Set") }
                        }
                        Text(
                            "Choose 1–1440 minutes.",
                            color = Muted,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
            item {
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Panel)
                ) {
                    Column(
                        Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "All time",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "${formatDuration(data.lifetimeSeconds)} · ${data.lifetimeCycles} cycles",
                            color = Accent
                        )
                        data.byExercise.toSortedMap().forEach { (name, stats) ->
                            Text(
                                "$name: ${formatDuration(stats.seconds)} · ${stats.cycles} cycles",
                                color = TextWhite
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PracticeHistoryCard(
    week: PracticePeriod,
    month: PracticePeriod,
    records: List<DailyPractice>,
    goalMinutes: Int,
    onSelectDay: (String) -> Unit
) {
    val totals =
        records.groupBy { it.day }.mapValues { (_, entries) -> entries.sumOf { it.seconds } }
    val weekDays = calendarDays(week.start, 7)
    val maxSeconds = weekDays.maxOf { totals[it] ?: 0L }.coerceAtLeast(1L)
    val monthDays = calendarDays(month.start, month.days)
    val offset = mondayOffset(month.start)
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Practice history",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                "${month.start.substring(0, 7)} · tap a date",
                color = Muted,
                style = MaterialTheme.typography.bodySmall
            )
            Row(Modifier.fillMaxWidth()) {
                listOf("M", "T", "W", "T", "F", "S", "S").forEach { label ->
                    Text(
                        label,
                        modifier = Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        color = Muted
                    )
                }
            }
            val slots = ((offset + monthDays.size + 6) / 7) * 7
            for (row in 0 until slots / 7) {
                Row(Modifier.fillMaxWidth()) {
                    for (column in 0..6) {
                        val index = row * 7 + column - offset
                        if (index !in monthDays.indices) {
                            Spacer(Modifier.weight(1f).height(48.dp))
                        } else {
                            val day = monthDays[index]
                            val seconds = totals[day] ?: 0L
                            val color = when {
                                seconds >= goalMinutes * 60L -> Accent
                                seconds > 0L -> Blue
                                else -> Panel2
                            }
                            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                FilledIconButton(
                                    onClick = { onSelectDay(day) },
                                    modifier = Modifier.size(44.dp).semantics {
                                        contentDescription =
                                            "$day, ${formatDuration(seconds)} practice"
                                    },
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = color,
                                        contentColor = if (seconds > 0) Color(0xFF003827) else TextWhite
                                    )
                                ) { Text(day.takeLast(2).toInt().toString()) }
                            }
                        }
                    }
                }
            }
            Text(
                "Blue: practiced · Green: goal met",
                color = Muted,
                style = MaterialTheme.typography.bodySmall
            )
            HorizontalDivider(color = Border)
            Text(
                "Week · ${week.start} – ${week.end}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            weekDays.forEach { day ->
                val seconds = totals[day] ?: 0L
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        day.substring(5),
                        color = Muted,
                        style = MaterialTheme.typography.labelMedium
                    )
                    LinearProgressIndicator(
                        progress = { seconds.toFloat() / maxSeconds },
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        formatDuration(seconds),
                        color = TextWhite,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }
}

private fun showDatePicker(context: Context, date: String, onSelected: (String) -> Unit) {
    val parts = date.split("-").map { it.toInt() }
    DatePickerDialog(context, { _, year, month, day ->
        onSelected(String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day))
    }, parts[0], parts[1] - 1, parts[2]).show()
}

@Composable
private fun StatisticsMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = RoundedCornerShape(12.dp), color = Panel2) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, color = Muted, style = MaterialTheme.typography.labelMedium)
            Text(
                value,
                color = TextWhite,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun PhraseLibraryEditor(
    vm: CycleViewModel,
    phrases: List<SavedPhrase>,
    status: String,
    onBack: () -> Unit
) {
    var phraseDialog by remember { mutableStateOf(false) }
    var phraseId by remember { mutableStateOf<String?>(null) }
    var phraseValues by remember { mutableStateOf<List<String>>(defaultPhrase()) }
    var deletePhrase by remember { mutableStateOf<SavedPhrase?>(null) }

    if (phraseDialog) {
        PhraseEditorDialog(
            editing = phraseId != null,
            values = phraseValues,
            onValuesChange = { phraseValues = it },
            onSave = { vm.savePhrase(phraseId, phraseValues) },
            saveError = { vm.builderStatus.value },
            onDismiss = { phraseDialog = false }
        )
    }
    deletePhrase?.let { phrase ->
        AlertDialog(
            onDismissRequest = { deletePhrase = null },
            title = { Text("Delete phrase?") },
            text = { Text("Delete ${phraseDisplayName(phrase.syllables)}? Phrases used by exercises cannot be deleted.") },
            confirmButton = { TextButton(onClick = { vm.deletePhrase(phrase.id); deletePhrase = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deletePhrase = null }) { Text("Cancel") } }
        )
    }
    Column(Modifier.fillMaxSize().background(Bg).safeDrawingPadding().imePadding().padding(horizontal = 14.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onBack) { Text("Back") }
            FilledIconButton(onClick = { phraseId = null; phraseValues = defaultPhrase(); phraseDialog = true }) {
                Icon(painterResource(android.R.drawable.ic_input_add), contentDescription = "Add phrase")
            }
            Text("Phrases", style = MaterialTheme.typography.titleLarge)
        }
        Text(status, color = Muted, style = MaterialTheme.typography.bodySmall)
        if (phrases.isEmpty()) Text("No phrases yet.", color = Muted)
        LazyColumn(contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(phrases, key = { _, phrase -> phrase.id }) { _, phrase ->
                Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(phraseDisplayName(phrase.syllables), fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = {
                                phraseId = phrase.id
                                phraseValues = phrase.syllables.toList(); phraseDialog = true
                            }) { Text("Edit") }
                            TextButton(onClick = { deletePhrase = phrase }) { Text("Delete") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PhraseEditorDialog(
    editing: Boolean,
    values: List<String>,
    onValuesChange: (List<String>) -> Unit,
    onSave: () -> Boolean,
    saveError: () -> String,
    onDismiss: () -> Unit
) {
    var error by remember { mutableStateOf("") }
    val maxHeight = (LocalConfiguration.current.screenHeightDp - 48).coerceAtLeast(200).dp
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth().imePadding().heightIn(max = maxHeight),
            shape = RoundedCornerShape(28.dp),
            color = Panel,
            border = BorderStroke(1.dp, Border)
        ) {
            Column(Modifier.padding(20.dp)) {
                Column(
                    modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(shape = RoundedCornerShape(14.dp), color = Accent.copy(alpha = 0.14f)) {
                            Icon(
                                painterResource(R.drawable.ic_phrases),
                                contentDescription = null,
                                tint = Accent,
                                modifier = Modifier.padding(12.dp).size(24.dp)
                            )
                        }
                        Column {
                            Text(
                                if (editing) "Edit phrase" else "New phrase",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text("Make it your own", color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Surface(shape = RoundedCornerShape(16.dp), color = Panel2, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Phrase name", color = Muted, style = MaterialTheme.typography.labelMedium)
                            Text(phraseDisplayName(values), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Syllables", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "Tap to change · Hold and drag to reorder",
                            color = Muted,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    PhraseSyllableEditor(values) {
                        onValuesChange(it)
                        error = ""
                    }
                    if (error.isNotEmpty()) {
                        Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Button(onClick = {
                        if (onSave()) onDismiss() else error = saveError()
                    }) { Text(if (editing) "Save changes" else "Save phrase") }
                }
            }
        }
    }
}

@Composable
private fun PhraseSyllableEditor(values: List<String>, onChange: (List<String>) -> Unit) {
    val latestValues by rememberUpdatedState(values)
    val latestOnChange by rememberUpdatedState(onChange)
    val rowSpacingPx = with(LocalDensity.current) { 56.dp.toPx() }
    var draggedIndex by remember { mutableIntStateOf(-1) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val dropIndex = if (draggedIndex >= 0) {
        (draggedIndex + (dragOffset / rowSpacingPx).roundToInt()).coerceIn(values.indices)
    } else -1
    val displayOrder = if (draggedIndex >= 0) {
        movePhraseSyllable(values.indices.toList(), draggedIndex, dropIndex)
    } else values.indices.toList()

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        displayOrder.forEachIndexed { position, index ->
            key(index) {
                val value = values[index]
                var open by remember { mutableStateOf(false) }
                Surface(
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                        .zIndex(if (draggedIndex == index) 1f else 0f)
                        .graphicsLayer {
                            translationY = if (draggedIndex == index) {
                                dragOffset - (position - draggedIndex) * rowSpacingPx
                            } else 0f
                        },
                    shape = RoundedCornerShape(14.dp),
                    color = if (draggedIndex == index) Color(0xFF30463F) else Panel2,
                    border = BorderStroke(1.dp, if (draggedIndex == index) Accent else Border)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            Surface(
                                onClick = { open = true },
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                                color = Color.Transparent
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 10.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(shape = CircleShape, color = Accent.copy(alpha = 0.14f)) {
                                        Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                                            Text("${position + 1}", color = Accent, style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                    Text(value, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                                    Text("Change", color = Muted, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                                syllables.forEach { syllable ->
                                    DropdownMenuItem(text = { Text(syllable) }, onClick = {
                                        latestOnChange(latestValues.toMutableList().apply { this[index] = syllable })
                                        open = false
                                    })
                                }
                            }
                        }
                        Box(
                            modifier = Modifier.size(48.dp)
                                .semantics {
                                    contentDescription = "Reorder syllable ${position + 1}: $value"
                                    customActions = buildList {
                                        if (index > 0) add(CustomAccessibilityAction("Move up") {
                                            latestOnChange(movePhraseSyllable(latestValues, index, index - 1))
                                            true
                                        })
                                        if (index < values.lastIndex) add(CustomAccessibilityAction("Move down") {
                                            latestOnChange(movePhraseSyllable(latestValues, index, index + 1))
                                            true
                                        })
                                    }
                                }
                                .pointerInput(index, values.size, rowSpacingPx) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { draggedIndex = index; dragOffset = 0f },
                                        onDragCancel = { draggedIndex = -1; dragOffset = 0f },
                                        onDragEnd = {
                                            val target = (index + (dragOffset / rowSpacingPx).roundToInt())
                                                .coerceIn(latestValues.indices)
                                            latestOnChange(movePhraseSyllable(latestValues, index, target))
                                            draggedIndex = -1
                                            dragOffset = 0f
                                        },
                                        onDrag = { change, amount ->
                                            change.consume()
                                            dragOffset = (dragOffset + amount.y).coerceIn(
                                                -index * rowSpacingPx,
                                                (values.lastIndex - index) * rowSpacingPx
                                            )
                                        }
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) { Text("↕", color = Muted, fontSize = 24.sp) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExerciseEditor(vm: CycleViewModel, onBack: () -> Unit) {
    val draft by vm.draft.collectAsStateWithLifecycle()
    val data by vm.data.collectAsStateWithLifecycle()
    val exerciseName by vm.exerciseName.collectAsStateWithLifecycle()
    val exerciseBpm by vm.exerciseBpm.collectAsStateWithLifecycle()
    val unapplied by vm.hasUnappliedChanges.collectAsStateWithLifecycle()
    val status by vm.builderStatus.collectAsStateWithLifecycle()
    val applied by vm.applied.collectAsStateWithLifecycle()
    val isPlaying by vm.isPlaying.collectAsStateWithLifecycle()
    val activeStep by vm.activeStepIndex.collectAsStateWithLifecycle()
    var selectedPresetName by rememberSaveable { mutableStateOf("") }
    var presetMenu by remember { mutableStateOf(false) }
    var confirmSave by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var configurationExpanded by rememberSaveable { mutableStateOf(false) }
    var addStepMenu by remember { mutableStateOf(false) }

    if (confirmSave) {
        AlertDialog(
            onDismissRequest = { confirmSave = false },
            title = { Text("Save exercise") },
            text = { Text("Save this exercise as a preset?") },
            confirmButton = {
                TextButton(onClick = {
                    confirmSave = false
                    if (vm.savePreset()) selectedPresetName = ""
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { confirmSave = false }) { Text("Cancel") } }
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete exercise") },
            text = { Text("Delete \"$selectedPresetName\"? This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    vm.deletePreset(selectedPresetName); selectedPresetName = ""
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
        )
    }

    Column(
        Modifier.fillMaxSize().background(Bg).safeDrawingPadding().imePadding()
            .padding(horizontal = 14.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            OutlinedButton(onClick = onBack) { Text("Back") }
            Text(
                "Exercise Builder",
                color = TextWhite,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Box {
                FilledIconButton(onClick = { addStepMenu = true }) {
                    Icon(painterResource(android.R.drawable.ic_input_add), contentDescription = "Add step")
                }
                DropdownMenu(expanded = addStepMenu, onDismissRequest = { addStepMenu = false }) {
                    DropdownMenuItem(text = { Text("Phrase step") }, onClick = { vm.addStep(); addStepMenu = false })
                    DropdownMenuItem(text = { Text("Pause step") }, onClick = { vm.addPauseStep(); addStepMenu = false })
                }
            }
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Panel)
        ) {
            Column(
                Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledIconButton(onClick = { confirmSave = true }) {
                        Icon(
                            painterResource(android.R.drawable.ic_menu_save),
                            contentDescription = "Save preset"
                        )
                    }
                    OutlinedIconButton(onClick = {
                        vm.resetDraft(); selectedPresetName = ""; presetMenu = false
                    }) {
                        Icon(
                            painterResource(android.R.drawable.ic_menu_revert),
                            contentDescription = "Reset exercise builder"
                        )
                    }
                    OutlinedIconButton(onClick = { confirmDelete = true }, enabled = data.presets.any { it.name == selectedPresetName }) {
                        Icon(
                            painterResource(android.R.drawable.ic_menu_delete),
                            contentDescription = "Delete selected preset"
                        )
                    }
                    Box {
                        OutlinedIconButton(
                            onClick = { presetMenu = true },
                            enabled = data.presets.isNotEmpty()
                        ) {
                            Icon(
                                painterResource(android.R.drawable.ic_menu_agenda),
                                contentDescription = "Select preset"
                            )
                        }
                        DropdownMenu(
                            expanded = presetMenu,
                            onDismissRequest = { presetMenu = false }) {
                            data.presets.forEach { preset ->
                                DropdownMenuItem(
                                    text = { Text("${preset.name} (${preset.bpm} BPM, ${preset.steps.size} steps)") },
                                    onClick = {
                                        selectedPresetName = preset.name; presetMenu =
                                        false; vm.loadPreset(preset)
                                    })
                            }
                        }
                    }
                }
                if (selectedPresetName.isNotBlank()) Text(
                    "Selected: $selectedPresetName",
                    color = Muted,
                    fontSize = 12.sp
                )
                Text(status, color = Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = Panel)
                ) {
                    Column(
                        Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "Exercise details",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (unapplied) Text("Draft changes", color = Yellow, fontSize = 12.sp)
                        OutlinedTextField(
                            value = exerciseName,
                            onValueChange = vm::setExerciseName,
                            label = { Text("Name") },
                            supportingText = { Text("${exerciseNameLength(exerciseName)} / $MAX_EXERCISE_NAME_LENGTH") },
                            isError = exerciseNameLength(exerciseName) > MAX_EXERCISE_NAME_LENGTH,
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp)
                        )
                        TextButton(onClick = { configurationExpanded = !configurationExpanded }) {
                            Text(if (configurationExpanded) "Configuration ▲" else "Configuration ▼")
                        }
                        if (configurationExpanded) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BpmControls(exerciseBpm, { vm.exerciseBpm.value }, vm::setExerciseBpm)
                        }
                        RepeatField(draft.repeat, vm::setDraftRepeat, modifier = Modifier.fillMaxWidth())
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = draft.alternateDirection,
                                onCheckedChange = vm::setAlternateDirection
                            )
                            Text("Alternate direction between runs", color = TextWhite)
                        }
                        if (draft.alternateDirection) {
                            Text(
                                "Example: 1 → 2 → 3, then 2 → 1",
                                color = Muted,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = draft.rampEnabled,
                                onCheckedChange = vm::setRampEnabled
                            )
                            Text("Increase BPM after each run", color = TextWhite)
                        }
                        if (draft.rampEnabled) {
                            Text(
                                "Starts at exercise BPM each time playback starts.",
                                color = Muted,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Increase: ${draft.rampIncrement} BPM",
                                    modifier = Modifier.weight(1f),
                                    color = TextWhite
                                )
                                OutlinedIconButton(
                                    onClick = { vm.setRampIncrement(draft.rampIncrement - 1) },
                                    enabled = draft.rampIncrement > 1,
                                    modifier = Modifier.semantics {
                                        contentDescription = "Decrease BPM increment"
                                    }) { Text("−") }
                                OutlinedIconButton(
                                    onClick = { vm.setRampIncrement(draft.rampIncrement + 1) },
                                    enabled = draft.rampIncrement < 50,
                                    modifier = Modifier.semantics {
                                        contentDescription = "Increase BPM increment"
                                    }) { Text("+") }
                            }
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Target: ${draft.rampTarget} BPM",
                                    modifier = Modifier.weight(1f),
                                    color = TextWhite
                                )
                                OutlinedIconButton(
                                    onClick = { vm.setRampTarget(draft.rampTarget - 1) },
                                    enabled = draft.rampTarget > draft.bpm,
                                    modifier = Modifier.semantics {
                                        contentDescription = "Decrease target BPM"
                                    }) { Text("−") }
                                OutlinedIconButton(
                                    onClick = { vm.setRampTarget(draft.rampTarget + 1) },
                                    enabled = draft.rampTarget < 300,
                                    modifier = Modifier.semantics {
                                        contentDescription = "Increase target BPM"
                                    }) { Text("+") }
                            }
                        }
                        }
                        if (draft.steps.isEmpty()) Text(
                            "No steps yet. Tap + to add a phrase or pause step.",
                            color = Muted,
                            fontSize = 13.sp
                        )
                    }
                }
            }
            itemsIndexed(draft.steps) { stepIndex, step ->
                val active = applied != null && isPlaying && activeStep == stepIndex
                var expanded by rememberSaveable { mutableStateOf(false) }
                val selectedPhrase = data.phrases.firstOrNull { it.id == step.phraseId }
                Surface(
                    Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = if (active) Color(0xFF30463F) else Panel,
                    border = if (active) BorderStroke(1.dp, Accent) else null
                ) {
                    Column(
                        Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = { expanded = !expanded },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(0.dp)
                            ) { Text("${if (step.isPause) "Pause" else "Step"} ${stepIndex + 1} ${if (expanded) "▲" else "▼"}", maxLines = 1) }
                            IconButton(
                                onClick = { vm.moveStep(stepIndex, -1) },
                                enabled = stepIndex > 0
                            ) {
                                Icon(
                                    painterResource(android.R.drawable.arrow_up_float),
                                    contentDescription = "Move step up"
                                )
                            }
                            IconButton(
                                onClick = { vm.moveStep(stepIndex, 1) },
                                enabled = stepIndex < draft.steps.lastIndex
                            ) {
                                Icon(
                                    painterResource(android.R.drawable.arrow_down_float),
                                    contentDescription = "Move step down"
                                )
                            }
                            val focusManager = LocalFocusManager.current
                            IconButton(onClick = { focusManager.clearFocus(); vm.duplicateStep(stepIndex) }) {
                                Icon(
                                    painterResource(R.drawable.ic_duplicate),
                                    contentDescription = "Duplicate step"
                                )
                            }
                            IconButton(onClick = { vm.deleteStep(stepIndex) }) {
                                Icon(
                                    painterResource(android.R.drawable.ic_menu_delete),
                                    contentDescription = "Delete step"
                                )
                            }
                        }
                        if (expanded) {
                        if (step.isPause) {
                            Text("${step.pauseBeats} ${if (step.pauseBeats == 1) "beat" else "beats"}", color = Muted)
                        } else {
                            Text(phraseDisplayName(selectedPhrase?.syllables ?: step.phrase), color = Muted, style = MaterialTheme.typography.bodyMedium)
                            PhraseTiles(selectedPhrase?.syllables ?: step.phrase, activeSlot = -1, landscape = false)
                        }
                        if (!step.isPause) {
                            var menuOpen by remember { mutableStateOf(false) }
                            Box {
                                OutlinedButton(onClick = { menuOpen = true }) { Text("Choose phrase") }
                                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                    data.phrases.forEach { phrase ->
                                        DropdownMenuItem(
                                            text = { Text(phraseDisplayName(phrase.syllables)) },
                                            onClick = { vm.selectStepPhrase(stepIndex, phrase.id); menuOpen = false }
                                        )
                                    }
                                }
                            }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Speed", color = Muted, modifier = Modifier.weight(1f))
                            var stepSpeedMenu by remember { mutableStateOf(false) }
                            Box {
                                OutlinedButton(onClick = { stepSpeedMenu = true }) { Text("${step.speed}x") }
                                DropdownMenu(expanded = stepSpeedMenu, onDismissRequest = { stepSpeedMenu = false }) {
                                    listOf(1, 2, 4).forEach { value ->
                                        DropdownMenuItem(
                                            text = { Text("${value}x") },
                                            onClick = { vm.updateStepSpeed(stepIndex, value); stepSpeedMenu = false }
                                        )
                                    }
                                }
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Cycles", color = Muted, modifier = Modifier.weight(1f))
                            OutlinedIconButton(
                                onClick = {
                                    vm.updateStepCycles(
                                        stepIndex,
                                        step.cycles - 1
                                    )
                                },
                                enabled = step.cycles > 1,
                                modifier = Modifier.semantics {
                                    contentDescription = "Decrease cycles"
                                }) {
                                Text("−", fontSize = 22.sp)
                            }
                            OutlinedTextField(
                                value = step.cycles.toString(),
                                onValueChange = {
                                    it.toIntOrNull()
                                        ?.let { value -> vm.updateStepCycles(stepIndex, value) }
                                },
                                label = { Text("Cycles") },
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                    keyboardType = KeyboardType.Number
                                ),
                                modifier = Modifier.width(100.dp),
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp)
                            )
                            OutlinedIconButton(
                                onClick = {
                                    vm.updateStepCycles(
                                        stepIndex,
                                        step.cycles + 1
                                    )
                                },
                                enabled = step.cycles < Int.MAX_VALUE,
                                modifier = Modifier.semantics {
                                    contentDescription = "Increase cycles"
                                }) {
                                Text("+", fontSize = 22.sp)
                            }
                        }
                        } else {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val focusManager = LocalFocusManager.current
                            Text("Pause beats", color = Muted, modifier = Modifier.weight(1f))
                            OutlinedIconButton(
                                onClick = { focusManager.clearFocus(); vm.updateStepPause(stepIndex, step.pauseBeats - 1) },
                                enabled = step.pauseBeats > 1,
                                modifier = Modifier.semantics { contentDescription = "Decrease pause beats" }
                            ) { Text("−", fontSize = 22.sp) }
                            PauseBeatsField(step.pauseBeats) { vm.updateStepPause(stepIndex, it) }
                            OutlinedIconButton(
                                onClick = { focusManager.clearFocus(); vm.updateStepPause(stepIndex, step.pauseBeats + 1) },
                                enabled = step.pauseBeats < Int.MAX_VALUE,
                                modifier = Modifier.semantics { contentDescription = "Increase pause beats" }
                            ) { Text("+", fontSize = 22.sp) }
                        }
                        }
                        }
                    }
                }
            }
        }
    }
}
