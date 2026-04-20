package com.joey.tracker

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import androidx.core.graphics.drawable.toBitmap
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.palette.graphics.Palette
import coil.compose.AsyncImage
import com.joey.tracker.ui.theme.SlateTrackerTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import kotlin.math.absoluteValue
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val Context.trackerStore by preferencesDataStore(name = "slate_tracker")

private object TrackerKeys {
    val profile = stringPreferencesKey("profile")
    val templates = stringPreferencesKey("templates")
    val logs = stringPreferencesKey("logs")
}

internal enum class Sex(val label: String, val mifflinOffset: Int) {
    MALE("Male", 5),
    FEMALE("Female", -161),
}

internal enum class Objective(val label: String) {
    CUT("Cut"),
    BULK("Bulk"),
}

internal enum class ActivityLevel(val label: String, val multiplier: Float) {
    VERY_LOW("Very low", 1.05f),
    LOW("Low", 1.10f),
    MODERATE("Moderate", 1.15f),
    HIGH("High", 1.20f),
}

internal enum class EntryKind(val label: String) {
    IN("Calories in"),
    OUT("Calories out"),
}

internal data class Profile(
    val isSetup: Boolean = false,
    val amoled: Boolean = false,
    val sex: Sex = Sex.MALE,
    val objective: Objective = Objective.CUT,
    val age: String = "29",
    val heightCm: String = "180",
    val weightKg: String = "82",
    val bodyFatPercent: String = "17",
    val activityLevel: ActivityLevel = ActivityLevel.MODERATE,
    val manualMaintenanceCalories: String = "",
) {
    fun ageValue(): Int = age.toIntOrNull()?.coerceIn(13, 95) ?: 29
    fun heightValue(): Float = heightCm.toFloatOrNull()?.coerceIn(120f, 230f) ?: 180f
    fun weightValue(): Float = weightKg.toFloatOrNull()?.coerceIn(35f, 260f) ?: 82f
    fun bodyFatValue(): Float = bodyFatPercent.toFloatOrNull()?.coerceIn(4f, 55f) ?: 17f

    fun bmrCalories(): Int {
        val weight = weightValue()
        val height = heightValue()
        val ageYears = ageValue()
        return (10f * weight + 6.25f * height - 5f * ageYears + sex.mifflinOffset)
            .roundToInt()
            .coerceAtLeast(1_000)
    }

    fun maintenanceCalories(): Int {
        manualMaintenanceCalories.toIntOrNull()
            ?.coerceAtLeast(1_200)
            ?.let { return it }
        return (bmrCalories() * activityLevel.multiplier).roundToInt().coerceAtLeast(1_200)
    }
}

internal data class EntryTemplate(
    val id: String,
    val kind: EntryKind,
    val label: String,
    val calories: Int,
    val photoUri: String? = null,
    val accentColor: Int? = null,
)

internal data class LoggedEntry(
    val id: String,
    val kind: EntryKind,
    val label: String,
    val calories: Int,
    val photoUri: String? = null,
    val accentColor: Int? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

internal data class DailyLog(
    val dateKey: String,
    val maintenanceCalories: Int,
    val objective: Objective,
    val weightKg: Float,
    val entries: List<LoggedEntry> = emptyList(),
)

internal data class HomeMetrics(
    val caloriesIn: Int,
    val caloriesOutExtra: Int,
    val caloriesOutTotal: Int,
    val difference: Int,
    val fatEquivalentGrams: Int,
    val growthEquivalentGrams: Int,
)

internal data class TrackerUiState(
    val profile: Profile = Profile(),
    val templates: List<EntryTemplate> = emptyList(),
    val logs: List<DailyLog> = emptyList(),
    val todayLog: DailyLog = DailyLog(
        dateKey = todayKey(),
        maintenanceCalories = Profile().maintenanceCalories(),
        objective = Profile().objective,
        weightKg = Profile().weightValue(),
    ),
    val loading: Boolean = true,
)

private class TrackerRepository(
    private val context: Context,
) {
    suspend fun loadProfile(): Profile = withContext(Dispatchers.IO) {
        profileFromJson(context.trackerStore.data.first()[TrackerKeys.profile])
    }

    suspend fun loadTemplates(): List<EntryTemplate> = withContext(Dispatchers.IO) {
        templatesFromJson(context.trackerStore.data.first()[TrackerKeys.templates])
    }

    suspend fun loadLogs(): MutableMap<String, DailyLog> = withContext(Dispatchers.IO) {
        logsFromJson(context.trackerStore.data.first()[TrackerKeys.logs])
    }

    suspend fun saveProfile(profile: Profile) {
        context.trackerStore.edit { prefs ->
            prefs[TrackerKeys.profile] = profile.toJson().toString()
        }
    }

    suspend fun saveTemplates(templates: List<EntryTemplate>) {
        context.trackerStore.edit { prefs ->
            prefs[TrackerKeys.templates] = templatesToJson(templates).toString()
        }
    }

    suspend fun saveLogs(logs: Map<String, DailyLog>) {
        context.trackerStore.edit { prefs ->
            prefs[TrackerKeys.logs] = logsToJson(logs).toString()
        }
    }

    suspend fun extractAccentColor(photoUri: String?): Int? = withContext(Dispatchers.IO) {
        val uri = photoUri?.let(Uri::parse) ?: return@withContext null
        runCatching {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            val bitmap = ImageDecoder.decodeDrawable(source).toBitmap(192, 192)
            Palette.from(bitmap).clearFilters().generate().dominantSwatch?.rgb
        }.getOrNull()
    }
}

class TrackerViewModel(
    application: Application,
) : AndroidViewModel(application) {
    private val repository = TrackerRepository(application)
    private val _uiState = MutableStateFlow(TrackerUiState())
    internal val uiState: StateFlow<TrackerUiState> = _uiState.asStateFlow()
    private val logsByDate = mutableMapOf<String, DailyLog>()

    init {
        load()
    }

    internal fun saveProfile(profile: Profile) {
        val normalized = profile.copy(isSetup = true)
        syncTodayLog(normalized)
        _uiState.value = buildUiState(
            profile = normalized,
            templates = _uiState.value.templates,
            loading = false,
        )
        viewModelScope.launch {
            repository.saveProfile(normalized)
            repository.saveLogs(logsByDate)
        }
    }

    internal fun addEntry(
        kind: EntryKind,
        label: String,
        caloriesText: String,
        photoUri: String?,
    ): Boolean {
        val calories = caloriesText.toIntOrNull()?.takeIf { it > 0 } ?: return false
        val cleanLabel = label.trim().ifBlank { if (kind == EntryKind.IN) "Food" else "Activity" }
        viewModelScope.launch {
            val accent = repository.extractAccentColor(photoUri)
            val entry = LoggedEntry(
                id = UUID.randomUUID().toString(),
                kind = kind,
                label = cleanLabel,
                calories = calories,
                photoUri = photoUri,
                accentColor = accent,
            )
            val today = ensureTodayLog(_uiState.value.profile)
            logsByDate[today.dateKey] = today.copy(entries = (today.entries + entry).sortedByDescending { it.createdAt })
            val updatedTemplates = upsertTemplate(
                _uiState.value.templates,
                EntryTemplate(
                    id = UUID.randomUUID().toString(),
                    kind = kind,
                    label = cleanLabel,
                    calories = calories,
                    photoUri = photoUri,
                    accentColor = accent,
                ),
            )
            _uiState.value = buildUiState(_uiState.value.profile, updatedTemplates, loading = false)
            repository.saveTemplates(updatedTemplates)
            repository.saveLogs(logsByDate)
        }
        return true
    }

    internal fun addFromTemplate(template: EntryTemplate) {
        val today = ensureTodayLog(_uiState.value.profile)
        logsByDate[today.dateKey] = today.copy(
            entries = (
                today.entries + LoggedEntry(
                    id = UUID.randomUUID().toString(),
                    kind = template.kind,
                    label = template.label,
                    calories = template.calories,
                    photoUri = template.photoUri,
                    accentColor = template.accentColor,
                )
                ).sortedByDescending { it.createdAt },
        )
        _uiState.value = buildUiState(_uiState.value.profile, _uiState.value.templates, loading = false)
        viewModelScope.launch {
            repository.saveLogs(logsByDate)
        }
    }

    internal fun deleteTodayEntry(entryId: String) {
        val today = ensureTodayLog(_uiState.value.profile)
        logsByDate[today.dateKey] = today.copy(entries = today.entries.filterNot { it.id == entryId })
        _uiState.value = buildUiState(_uiState.value.profile, _uiState.value.templates, loading = false)
        viewModelScope.launch {
            repository.saveLogs(logsByDate)
        }
    }

    private fun load() {
        viewModelScope.launch {
            runCatching {
                val profile = repository.loadProfile()
                val templates = repository.loadTemplates()
                val logs = repository.loadLogs()
                logsByDate.clear()
                logsByDate.putAll(logs)
                syncTodayLog(profile)
                _uiState.value = buildUiState(profile, templates, loading = false)
            }.getOrElse {
                logsByDate.clear()
                val fallback = Profile()
                syncTodayLog(fallback)
                _uiState.value = buildUiState(fallback, emptyList(), loading = false)
            }
        }
    }

    private fun buildUiState(
        profile: Profile,
        templates: List<EntryTemplate>,
        loading: Boolean,
    ): TrackerUiState {
        val today = ensureTodayLog(profile)
        val logs = logsByDate.values.sortedByDescending { it.dateKey }
        return TrackerUiState(
            profile = profile,
            templates = templates.sortedWith(compareBy(EntryTemplate::kind, EntryTemplate::label)),
            logs = logs,
            todayLog = today,
            loading = loading,
        )
    }

    private fun syncTodayLog(profile: Profile) {
        val key = todayKey()
        val existing = logsByDate[key]
        logsByDate[key] = DailyLog(
            dateKey = key,
            maintenanceCalories = profile.maintenanceCalories(),
            objective = profile.objective,
            weightKg = profile.weightValue(),
            entries = existing?.entries.orEmpty(),
        )
    }

    private fun ensureTodayLog(profile: Profile): DailyLog {
        val key = todayKey()
        return logsByDate[key] ?: DailyLog(
            dateKey = key,
            maintenanceCalories = profile.maintenanceCalories(),
            objective = profile.objective,
            weightKg = profile.weightValue(),
            entries = emptyList(),
        ).also { logsByDate[key] = it }
    }

    private fun upsertTemplate(
        templates: List<EntryTemplate>,
        incoming: EntryTemplate,
    ): List<EntryTemplate> {
        val existing = templates.firstOrNull {
            it.kind == incoming.kind && it.label.equals(incoming.label, ignoreCase = true)
        }
        return if (existing == null) {
            templates + incoming
        } else {
            templates.map {
                if (it.id == existing.id) {
                    existing.copy(
                        calories = incoming.calories,
                        photoUri = incoming.photoUri ?: existing.photoUri,
                        accentColor = incoming.accentColor ?: existing.accentColor,
                    )
                } else {
                    it
                }
            }
        }
    }
}

class MainActivity : ComponentActivity() {
    private val viewModel by viewModels<TrackerViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            SlateTrackerTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    if (!state.profile.isSetup) {
                        ProfileSetupScreen(
                            initialProfile = state.profile,
                            onSave = viewModel::saveProfile,
                        )
                    } else {
                        TrackerHome(
                            state = state,
                            onSaveProfile = viewModel::saveProfile,
                            onAddEntry = viewModel::addEntry,
                            onAddFromTemplate = viewModel::addFromTemplate,
                            onDeleteTodayEntry = viewModel::deleteTodayEntry,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrackerHome(
    state: TrackerUiState,
    onSaveProfile: (Profile) -> Unit,
    onAddEntry: (EntryKind, String, String, String?) -> Boolean,
    onAddFromTemplate: (EntryTemplate) -> Unit,
    onDeleteTodayEntry: (String) -> Unit,
) {
    var editorOpen by rememberSaveable { mutableStateOf(false) }
    var dialogKind by rememberSaveable { mutableStateOf<EntryKind?>(null) }
    val metrics = state.todayLog.metrics()

    if (editorOpen) {
        ProfileEditorScreen(
            initialProfile = state.profile,
            onSave = {
                onSaveProfile(it)
                editorOpen = false
            },
            onDismiss = { editorOpen = false },
        )
        return
    }

    dialogKind?.let { kind ->
        EntryDialog(
            kind = kind,
            templates = state.templates.filter { it.kind == kind },
            onDismiss = { dialogKind = null },
            onSave = { label, calories, photoUri ->
                if (onAddEntry(kind, label, calories, photoUri)) {
                    dialogKind = null
                }
            },
            onAddFromTemplate = {
                onAddFromTemplate(it)
                dialogKind = null
            },
        )
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Calorie Tracker", fontWeight = FontWeight.SemiBold)
                        Text(
                            "food against movement",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    FilledIconButton(onClick = { editorOpen = true }) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Profile and settings")
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                DifferenceHeader(
                    profile = state.profile,
                    metrics = metrics,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            item {
                BalanceCard(
                    metrics = metrics,
                    maintenanceCalories = state.todayLog.maintenanceCalories,
                    onAddIn = { dialogKind = EntryKind.IN },
                    onAddOut = { dialogKind = EntryKind.OUT },
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            item {
                TodayEntriesSection(
                    entries = state.todayLog.entries,
                    onDeleteTodayEntry = onDeleteTodayEntry,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            item {
                CalendarHistoryCard(
                    logs = state.logs,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            item {
                Spacer(
                    modifier = Modifier
                        .navigationBarsPadding()
                        .height(20.dp),
                )
            }
        }
    }
}

@Composable
private fun DifferenceHeader(
    profile: Profile,
    metrics: HomeMetrics,
    modifier: Modifier = Modifier,
) {
    val differenceColor = when {
        metrics.difference < 0 -> Color(0xFF1FA463)
        metrics.difference > 0 -> Color(0xFFD65A45)
        else -> MaterialTheme.colorScheme.onSurface
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(28.dp))
                .padding(horizontal = 20.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "Today's difference",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                signedCalories(metrics.difference),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = differenceColor,
            )
            Text(
                objectiveSubtitle(profile.objective, metrics),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun SummaryPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(value, fontWeight = FontWeight.Bold)
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun BalanceCard(
    metrics: HomeMetrics,
    maintenanceCalories: Int,
    onAddIn: () -> Unit,
    onAddOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val heavierSide = maxOf(metrics.caloriesIn, metrics.caloriesOutTotal, 1_000)
    val balanceRatio = ((metrics.caloriesOutTotal - metrics.caloriesIn).toFloat() / heavierSide.toFloat())
        .coerceIn(-1f, 1f)
    val tilt = balanceRatio * 13f
    val density = LocalDensity.current
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(32.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(32.dp))
                .padding(horizontal = 18.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "Balance",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "Tap either side to log food or movement.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp),
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val cardWidth = 148.dp
                    val cardHeight = 116.dp
                    val widthPx = with(density) { maxWidth.toPx() }
                    val heightPx = with(density) { maxHeight.toPx() }
                    val centerX = widthPx / 2f
                    val baseY = heightPx * 0.88f
                    val pivotY = heightPx * 0.33f
                    val beamHalf = widthPx * 0.24f
                    val beamStroke = minOf(widthPx, heightPx) * 0.028f
                    val beamRadians = Math.toRadians(tilt.toDouble()).toFloat()
                    val beamRise = beamHalf * sin(beamRadians)
                    val tiltRadians = Math.toRadians(tilt.toDouble()).toFloat()
                    val leftBeam = Offset(
                        x = centerX - beamHalf * cos(tiltRadians),
                        y = pivotY - beamRise,
                    )
                    val rightBeam = Offset(
                        x = centerX + beamHalf * cos(tiltRadians),
                        y = pivotY + beamRise,
                    )
                    val supportDrop = heightPx * 0.11f
                    val cardWidthPx = with(density) { cardWidth.toPx() }
                    val cardHeightPx = with(density) { cardHeight.toPx() }
                    val stemWidth = widthPx * 0.04f
                    val panelGap = with(density) { 14.dp.toPx() }
                    val leftCardCenterY = leftBeam.y + supportDrop + cardHeightPx / 2f + panelGap
                    val rightCardCenterY = rightBeam.y + supportDrop + cardHeightPx / 2f + panelGap
                    val leftCardLeft = with(density) { (leftBeam.x - cardWidthPx / 2f).toDp() }
                    val rightCardLeft = with(density) { (rightBeam.x - cardWidthPx / 2f).toDp() }
                    val leftCardTop = with(density) { (leftCardCenterY - cardHeightPx / 2f).toDp() }
                    val rightCardTop = with(density) { (rightCardCenterY - cardHeightPx / 2f).toDp() }
                    val inAccent = if (metrics.caloriesIn > metrics.caloriesOutTotal) Color(0xFFD65A45) else MaterialTheme.colorScheme.outline
                    val outAccent = if (metrics.caloriesOutTotal > metrics.caloriesIn) Color(0xFF1FA463) else MaterialTheme.colorScheme.outline
                    val beamColor = MaterialTheme.colorScheme.onSurface
                    val pivotOuter = MaterialTheme.colorScheme.background
                    val pivotInner = MaterialTheme.colorScheme.surface
                    val baseShadow = beamColor.copy(alpha = 0.08f)

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawRoundRect(
                            color = baseShadow,
                            topLeft = Offset(centerX - widthPx * 0.18f, baseY - heightPx * 0.03f),
                            size = Size(widthPx * 0.36f, heightPx * 0.04f),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(34f, 34f),
                        )
                        drawRoundRect(
                            color = beamColor,
                            topLeft = Offset(centerX - stemWidth / 2f, pivotY + heightPx * 0.02f),
                            size = Size(stemWidth, baseY - pivotY - heightPx * 0.05f),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(24f, 24f),
                        )
                        drawCircle(
                            color = pivotOuter,
                            radius = minOf(widthPx, heightPx) * 0.07f,
                            center = Offset(centerX, pivotY),
                        )
                        drawLine(
                            color = beamColor,
                            start = leftBeam,
                            end = rightBeam,
                            strokeWidth = beamStroke,
                            cap = StrokeCap.Round,
                        )
                        drawCircle(
                            color = pivotInner,
                            radius = minOf(widthPx, heightPx) * 0.043f,
                            center = Offset(centerX, pivotY),
                        )
                        drawCircle(
                            color = beamColor,
                            radius = minOf(widthPx, heightPx) * 0.018f,
                            center = Offset(centerX, pivotY),
                        )
                        drawLine(
                            color = inAccent.copy(alpha = 0.45f),
                            start = leftBeam,
                            end = Offset(leftBeam.x, leftCardCenterY - cardHeightPx / 2f),
                            strokeWidth = beamStroke * 0.2f,
                            cap = StrokeCap.Round,
                        )
                        drawLine(
                            color = outAccent.copy(alpha = 0.45f),
                            start = rightBeam,
                            end = Offset(rightBeam.x, rightCardCenterY - cardHeightPx / 2f),
                            strokeWidth = beamStroke * 0.2f,
                            cap = StrokeCap.Round,
                        )
                    }

                    BalancePane(
                        title = "Calories in",
                        value = metrics.caloriesIn.toString(),
                        supporting = "tap to add food",
                        accent = Color(0xFFD65A45),
                        modifier = Modifier.offset(x = leftCardLeft, y = leftCardTop),
                        width = cardWidth,
                        minHeight = cardHeight,
                        onClick = onAddIn,
                    )
                    BalancePane(
                        title = "Calories out",
                        value = metrics.caloriesOutTotal.toString(),
                        supporting = "$maintenanceCalories base • ${metrics.caloriesOutExtra} added",
                        accent = Color(0xFF1FA463),
                        modifier = Modifier.offset(x = rightCardLeft, y = rightCardTop),
                        width = cardWidth,
                        minHeight = cardHeight,
                        onClick = onAddOut,
                    )
                }
            }
        }
    }
}

@Composable
private fun BalancePane(
    title: String,
    value: String,
    supporting: String,
    accent: Color,
    modifier: Modifier = Modifier,
    width: androidx.compose.ui.unit.Dp = 132.dp,
    minHeight: androidx.compose.ui.unit.Dp = 126.dp,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    Card(
        modifier = modifier
            .width(width)
            .heightIn(min = minHeight)
            .clickable(onClick = onClick),
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                .padding(horizontal = 12.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
            horizontalAlignment = Alignment.Start,
        ) {
            Box(
                modifier = Modifier
                    .size(width = 34.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(accent),
            )
            Text(
                title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                value,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                supporting,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TodayEntriesSection(
    entries: List<LoggedEntry>,
    onDeleteTodayEntry: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val intakeEntries = entries.filter { it.kind == EntryKind.IN }
    val outputEntries = entries.filter { it.kind == EntryKind.OUT }
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(28.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Today", fontWeight = FontWeight.SemiBold)
            EntryBucket(
                title = "Calories in",
                accent = Color(0xFFD65A45),
                entries = intakeEntries,
                emptyLabel = "No food logged yet.",
                onDeleteTodayEntry = onDeleteTodayEntry,
            )
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant),
            )
            EntryBucket(
                title = "Calories out",
                accent = Color(0xFF1FA463),
                entries = outputEntries,
                emptyLabel = "No activity logged yet.",
                onDeleteTodayEntry = onDeleteTodayEntry,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EntryBucket(
    title: String,
    accent: Color,
    entries: List<LoggedEntry>,
    emptyLabel: String,
    onDeleteTodayEntry: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(accent),
            )
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(
                entries.sumOf { it.calories }.toString(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelLarge,
            )
        }
        if (entries.isEmpty()) {
            Text(
                emptyLabel,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                entries.forEach { entry ->
                    TodayEntryChip(
                        entry = entry,
                        accent = accent,
                        onDelete = { onDeleteTodayEntry(entry.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun TodayEntryChip(
    entry: LoggedEntry,
    accent: Color,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(width = 3.dp, height = 24.dp)
                .clip(CircleShape)
                .background(accent),
        )
        if (entry.photoUri != null) {
            AsyncImage(
                model = entry.photoUri,
                contentDescription = entry.label,
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(10.dp)),
                contentScale = ContentScale.Crop,
            )
        }
        Text(
            "${if (entry.kind == EntryKind.IN) "+" else "-"}${entry.calories} ${entry.label}",
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        FilledIconButton(
            onClick = onDelete,
            modifier = Modifier.size(24.dp),
            shape = CircleShape,
        ) {
            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete entry", modifier = Modifier.size(12.dp))
        }
    }
}

@Composable
private fun CalendarHistoryCard(
    logs: List<DailyLog>,
    modifier: Modifier = Modifier,
) {
    val month = YearMonth.now()
    val startOffset = month.atDay(1).dayOfWeek.mondayOffset()
    val totalDays = month.lengthOfMonth()
    val cells = List(startOffset) { null } + (1..totalDays).map { month.atDay(it) }
    val logMap = logs.associateBy { it.dateKey }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(28.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("History", fontWeight = FontWeight.SemiBold)
            Text(
                "Each day shows the surplus or deficit written directly in the calendar.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf("M", "T", "W", "T", "F", "S", "S").forEach { dayLabel ->
                    Text(
                        dayLabel,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            cells.chunked(7).forEach { week ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    repeat(7) { index ->
                        val date = week.getOrNull(index)
                        CalendarCell(
                            date = date,
                            log = date?.let { logMap[it.format(DateTimeFormatter.ISO_LOCAL_DATE)] },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarCell(
    date: LocalDate?,
    log: DailyLog?,
    modifier: Modifier = Modifier,
) {
    val difference = log?.metrics()?.difference
    val background = when {
        date == null -> Color.Transparent
        date == LocalDate.now() -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f)
        else -> MaterialTheme.colorScheme.surface
    }
    val valueColor = when {
        difference == null -> MaterialTheme.colorScheme.onSurfaceVariant
        difference < 0 -> Color(0xFF1FA463)
        difference > 0 -> Color(0xFFD65A45)
        else -> MaterialTheme.colorScheme.onSurface
    }
    Column(
        modifier = modifier
            .height(62.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(background)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            date?.dayOfMonth?.toString().orEmpty(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            when {
                difference == null -> ""
                difference > 0 -> "+$difference"
                else -> difference.toString()
            },
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
            textAlign = TextAlign.End,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ProfileSetupScreen(
    initialProfile: Profile,
    onSave: (Profile) -> Unit,
) {
    ProfileEditorScaffold(
        title = "Set Up Your Profile",
        subtitle = "One-time setup: sex, objective, body stats, and general activity level.",
        initialProfile = initialProfile,
        allowDismiss = false,
        onSave = onSave,
        onDismiss = null,
    )
}

@Composable
private fun ProfileEditorScreen(
    initialProfile: Profile,
    onSave: (Profile) -> Unit,
    onDismiss: () -> Unit,
) {
    ProfileEditorScaffold(
        title = "Profile & Settings",
        subtitle = "Change your body stats, goal, and activity multiplier whenever you want.",
        initialProfile = initialProfile,
        allowDismiss = true,
        onSave = onSave,
        onDismiss = onDismiss,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ProfileEditorScaffold(
    title: String,
    subtitle: String,
    initialProfile: Profile,
    allowDismiss: Boolean,
    onSave: (Profile) -> Unit,
    onDismiss: (() -> Unit)?,
) {
    var profile by remember(initialProfile) { mutableStateOf(initialProfile) }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(title, fontWeight = FontWeight.SemiBold)
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    if (allowDismiss && onDismiss != null) {
                        TextButton(onClick = onDismiss) { Text("Close") }
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                SectionCard(
                    title = "Body",
                    subtitle = "Baseline calories out are BMR adjusted by a NEAT factor, unless you override it manually.",
                    modifier = Modifier.padding(horizontal = 16.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CompactNumberField(
                            modifier = Modifier.weight(1f),
                            label = "Age",
                            value = profile.age,
                            onValueChange = { profile = profile.copy(age = digitsOnly(it)) },
                        )
                        CompactNumberField(
                            modifier = Modifier.weight(1f),
                            label = "Height cm",
                            value = profile.heightCm,
                            onValueChange = { profile = profile.copy(heightCm = digitsOnly(it)) },
                        )
                        CompactNumberField(
                            modifier = Modifier.weight(1f),
                            label = "Weight kg",
                            value = profile.weightKg,
                            onValueChange = { profile = profile.copy(weightKg = decimalInput(it)) },
                        )
                    }
                    CompactNumberField(
                        modifier = Modifier.fillMaxWidth(),
                        label = "Body fat %",
                        value = profile.bodyFatPercent,
                        onValueChange = { profile = profile.copy(bodyFatPercent = decimalInput(it)) },
                    )
                    CompactNumberField(
                        modifier = Modifier.fillMaxWidth(),
                        label = "Manual calories out override",
                        value = profile.manualMaintenanceCalories,
                        onValueChange = { profile = profile.copy(manualMaintenanceCalories = digitsOnly(it)) },
                    )
                }
            }
            item {
                SectionCard(
                    title = "Profile",
                    subtitle = "Choose a NEAT factor only. Steps, walking, workouts, and all other activity should be added manually on the home screen.",
                    modifier = Modifier.padding(horizontal = 16.dp),
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Sex.entries.forEach { option: Sex ->
                            FilterChip(
                                selected = profile.sex == option,
                                onClick = { profile = profile.copy(sex = option) },
                                label = { Text(option.label) },
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Objective.entries.forEach { option: Objective ->
                            FilterChip(
                                selected = profile.objective == option,
                                onClick = { profile = profile.copy(objective = option) },
                                label = { Text(option.label) },
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ActivityLevel.entries.forEach { option: ActivityLevel ->
                            FilterChip(
                                selected = profile.activityLevel == option,
                                onClick = { profile = profile.copy(activityLevel = option) },
                                label = { Text(option.label) },
                            )
                        }
                    }
                    SummaryPill(
                        label = "Base calories out",
                        value = "${profile.maintenanceCalories()} kcal/day",
                    )
                    SummaryPill(
                        label = "BMR",
                        value = "${profile.bmrCalories()} kcal/day",
                    )
                }
            }
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        Spacer(modifier = Modifier.weight(1f))
                        TextButton(onClick = { onSave(profile.copy(isSetup = true)) }) {
                            Text("Save")
                        }
                    }
                }
            }
            item {
                Spacer(
                    modifier = Modifier
                        .navigationBarsPadding()
                        .height(18.dp),
                )
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(28.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            content()
        }
    }
}

@Composable
private fun CompactNumberField(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        modifier = modifier,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EntryDialog(
    kind: EntryKind,
    templates: List<EntryTemplate>,
    onDismiss: () -> Unit,
    onSave: (String, String, String?) -> Unit,
    onAddFromTemplate: (EntryTemplate) -> Unit,
) {
    val context = LocalContext.current
    var label by rememberSaveable { mutableStateOf("") }
    var calories by rememberSaveable { mutableStateOf("") }
    var photoUri by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        bitmap ?: return@rememberLauncherForActivityResult
        photoUri = saveCapturedPhoto(context, bitmap)
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        photoUri = uri.toString()
    }

    val filtered = remember(query, templates) {
        templates.filter { it.label.contains(query, ignoreCase = true) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (kind == EntryKind.IN) "Add calories in" else "Add calories out") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                CompactNumberField(
                    modifier = Modifier.fillMaxWidth(),
                    label = "Calories",
                    value = calories,
                    onValueChange = { calories = digitsOnly(it) },
                )
                if (photoUri != null) {
                    AsyncImage(
                        model = photoUri,
                        contentDescription = label.ifBlank { "Selected photo" },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(132.dp)
                            .clip(RoundedCornerShape(18.dp)),
                        contentScale = ContentScale.Crop,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(
                        onClick = { camera.launch(null) },
                        label = { Text(if (photoUri == null) "Take photo" else "Retake") },
                        leadingIcon = { Icon(Icons.Rounded.PhotoCamera, contentDescription = null) },
                    )
                    AssistChip(
                        onClick = { picker.launch(arrayOf("image/*")) },
                        label = { Text("Choose photo") },
                    )
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search previous labels") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    filtered.take(12).forEach { template ->
                        TemplateChip(
                            template = template,
                            onClick = { onAddFromTemplate(template) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(label, calories, photoUri) }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun TemplateChip(
    template: EntryTemplate,
    onClick: () -> Unit,
) {
    val accent = template.accentColor?.let(::Color)
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (template.photoUri != null) {
            AsyncImage(
                model = template.photoUri,
                contentDescription = template.label,
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(10.dp)),
                contentScale = ContentScale.Crop,
            )
        }
        Column {
            Text(template.label, style = MaterialTheme.typography.bodySmall, maxLines = 1)
            Text(
                template.calories.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = accent ?: MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun DailyLog.metrics(): HomeMetrics {
    val caloriesIn = entries.filter { it.kind == EntryKind.IN }.sumOf { it.calories }
    val caloriesOutExtra = entries.filter { it.kind == EntryKind.OUT }.sumOf { it.calories }
    val caloriesOutTotal = maintenanceCalories + caloriesOutExtra
    val difference = caloriesIn - caloriesOutTotal
    val fatEquivalentGrams = ((difference.absoluteValue / KCAL_PER_KG_FAT) * 1_000f).roundToInt()
    val growthEquivalentGrams = ((difference.coerceAtLeast(0) / KCAL_PER_KG_GROWTH_SUPPORT) * 1_000f).roundToInt()
    return HomeMetrics(
        caloriesIn = caloriesIn,
        caloriesOutExtra = caloriesOutExtra,
        caloriesOutTotal = caloriesOutTotal,
        difference = difference,
        fatEquivalentGrams = fatEquivalentGrams,
        growthEquivalentGrams = growthEquivalentGrams,
    )
}

private fun objectiveSubtitle(
    objective: Objective,
    metrics: HomeMetrics,
): String = when (objective) {
    Objective.CUT -> {
        val direction = if (metrics.difference <= 0) "fat-loss" else "fat-gain"
        "Roughly ${metrics.fatEquivalentGrams} g of $direction worth of energy."
    }

    Objective.BULK -> {
        if (metrics.difference > 0) {
            "Roughly enough surplus to support ${metrics.growthEquivalentGrams} g worth of growth energy."
        } else {
            "Still ${metrics.difference.absoluteValue} kcal short of a surplus."
        }
    }
}

private fun profileFromJson(raw: String?): Profile {
    if (raw.isNullOrBlank()) return Profile()
    val json = runCatching { JSONObject(raw) }.getOrNull() ?: return Profile()
    return Profile(
        isSetup = json.optBoolean("isSetup", false),
        amoled = json.optBoolean("amoled", false),
        sex = enumOrDefault(json.optString("sex"), Sex.MALE),
        objective = enumOrDefault(json.optString("objective"), Objective.CUT),
        age = json.optString("age", "29"),
        heightCm = json.optString("heightCm", "180"),
        weightKg = json.optString("weightKg", "82"),
        bodyFatPercent = json.optString("bodyFatPercent", "17"),
        activityLevel = enumOrDefault(json.optString("activityLevel"), ActivityLevel.MODERATE),
        manualMaintenanceCalories = json.optString("manualMaintenanceCalories", ""),
    )
}

private fun Profile.toJson(): JSONObject = JSONObject().apply {
    put("isSetup", isSetup)
    put("amoled", amoled)
    put("sex", sex.name)
    put("objective", objective.name)
    put("age", age)
    put("heightCm", heightCm)
    put("weightKg", weightKg)
    put("bodyFatPercent", bodyFatPercent)
    put("activityLevel", activityLevel.name)
    put("manualMaintenanceCalories", manualMaintenanceCalories)
}

private fun EntryTemplate.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("kind", kind.name)
    put("label", label)
    put("calories", calories)
    put("photoUri", photoUri ?: JSONObject.NULL)
    put("accentColor", accentColor ?: JSONObject.NULL)
}

private fun LoggedEntry.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("kind", kind.name)
    put("label", label)
    put("calories", calories)
    put("photoUri", photoUri ?: JSONObject.NULL)
    put("accentColor", accentColor ?: JSONObject.NULL)
    put("createdAt", createdAt)
}

private fun DailyLog.toJson(): JSONObject = JSONObject().apply {
    put("dateKey", dateKey)
    put("maintenanceCalories", maintenanceCalories)
    put("objective", objective.name)
    put("weightKg", weightKg.toDouble())
    put(
        "entries",
        JSONArray().apply {
            entries.forEach { put(it.toJson()) }
        },
    )
}

private fun templatesFromJson(raw: String?): List<EntryTemplate> {
    if (raw.isNullOrBlank()) return emptyList()
    val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
    return buildList {
        for (index in 0 until array.length()) {
            val json = array.optJSONObject(index) ?: continue
            add(
                EntryTemplate(
                    id = json.optString("id", UUID.randomUUID().toString()),
                    kind = enumOrDefault(json.optString("kind"), EntryKind.IN),
                    label = json.optString("label", "Entry"),
                    calories = json.optInt("calories", 0),
                    photoUri = json.optString("photoUri").takeIf { it.isNotBlank() && it != "null" },
                    accentColor = json.takeIf { !it.isNull("accentColor") }?.optInt("accentColor"),
                ),
            )
        }
    }
}

private fun templatesToJson(templates: List<EntryTemplate>): JSONArray = JSONArray().apply {
    templates.forEach { put(it.toJson()) }
}

private fun logsFromJson(raw: String?): MutableMap<String, DailyLog> {
    if (raw.isNullOrBlank()) return mutableMapOf()
    val objectJson = runCatching { JSONObject(raw) }.getOrNull() ?: return mutableMapOf()
    val result = mutableMapOf<String, DailyLog>()
    objectJson.keys().forEach { dateKey ->
        val node = objectJson.opt(dateKey)
        val recordObject = node as? JSONObject
        val entriesJson = recordObject?.optJSONArray("entries") ?: (node as? JSONArray) ?: JSONArray()
        val entries = buildList {
            for (index in 0 until entriesJson.length()) {
                val json = entriesJson.optJSONObject(index) ?: continue
                add(
                    LoggedEntry(
                        id = json.optString("id", UUID.randomUUID().toString()),
                        kind = enumOrDefault(json.optString("kind"), EntryKind.IN),
                        label = json.optString("label", "Entry"),
                        calories = json.optInt("calories", 0),
                        photoUri = json.optString("photoUri").takeIf { it.isNotBlank() && it != "null" },
                        accentColor = json.takeIf { !it.isNull("accentColor") }?.optInt("accentColor"),
                        createdAt = json.optLong("createdAt", System.currentTimeMillis()),
                    ),
                )
            }
        }
        result[dateKey] = DailyLog(
            dateKey = dateKey,
            maintenanceCalories = recordObject?.optInt("maintenanceCalories")
                ?: Profile().maintenanceCalories(),
            objective = enumOrDefault(recordObject?.optString("objective"), Objective.CUT),
            weightKg = recordObject?.optDouble("weightKg")?.toFloat() ?: Profile().weightValue(),
            entries = entries,
        )
    }
    return result
}

private fun logsToJson(logs: Map<String, DailyLog>): JSONObject = JSONObject().apply {
    logs.forEach { (key, value) ->
        put(key, value.toJson())
    }
}

private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, fallback: T): T =
    runCatching { enumValueOf<T>(raw.orEmpty()) }.getOrDefault(fallback)

private fun digitsOnly(value: String): String = value.filter { it.isDigit() }

private fun decimalInput(value: String): String {
    val sanitized = value.filter { it.isDigit() || it == '.' }
    val dot = sanitized.indexOf('.')
    return if (dot == -1) sanitized else {
        buildString {
            append(sanitized.substring(0, dot + 1))
            append(sanitized.substring(dot + 1).replace(".", ""))
        }
    }
}

private fun signedCalories(value: Int): String = if (value > 0) "+$value calories" else "$value calories"

private fun DayOfWeek.mondayOffset(): Int = value - 1

private fun todayKey(): String = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)

private fun saveCapturedPhoto(context: Context, bitmap: Bitmap): String? = runCatching {
    val directory = File(context.filesDir, "entry-photos").apply { mkdirs() }
    val file = File(directory, "entry-${System.currentTimeMillis()}.jpg")
    FileOutputStream(file).use { output ->
        bitmap.compress(Bitmap.CompressFormat.JPEG, 92, output)
    }
    Uri.fromFile(file).toString()
}.getOrNull()

private const val KCAL_PER_KG_FAT = 7_700f
private const val KCAL_PER_KG_GROWTH_SUPPORT = 2_500f
