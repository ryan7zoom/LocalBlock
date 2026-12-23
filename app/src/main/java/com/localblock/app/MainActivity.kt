package com.localblock.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.localblock.app.ui.theme.LocalBlockTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LocalBlockTheme {
                LocalBlockScreen()
            }
        }
    }
}

private enum class AppTab(val label: String) {
    HOME("Home"),
    ACTIVITY("Activity"),
    SETTINGS("Settings")
}

private data class DurationPreset(
    val label: String,
    val minutes: Long
)

private val DEFAULT_PRESETS = listOf(
    DurationPreset("30m", 30L),
    DurationPreset("1h", 60L),
    DurationPreset("2h", 120L),
    DurationPreset("5h", 300L)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalBlockScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val sessionStore = remember { BlockSessionStore(context) }
    val usageLogStore = remember { UsageLogStore(context) }

    var currentTab by remember { mutableStateOf(AppTab.HOME) }
    var installedApps by remember { mutableStateOf<List<LaunchableApp>>(emptyList()) }
    var selectedPackages by remember { mutableStateOf(sessionStore.blockedPackages) }

    var selectedDurationMinutes by remember { mutableLongStateOf(60L) }
    var isCustomDurationSelected by remember { mutableStateOf(false) }

    var showAppPickerSheet by remember { mutableStateOf(false) }
    var showCustomDialog by remember { mutableStateOf(false) }
    var showStrictConfirmDialog by remember { mutableStateOf(false) }

    var isAccessibilityEnabled by remember {
        mutableStateOf(ServiceStatusHelper.isAccessibilityServiceEnabled(context))
    }
    var isNotificationEnabled by remember {
        mutableStateOf(ServiceStatusHelper.isNotificationListenerEnabled(context))
    }

    var isBlockingActive by remember { mutableStateOf(sessionStore.isBlockingActive()) }
    var isStrictActive by remember { mutableStateOf(sessionStore.isStrictModeActive()) }
    var remainingMillis by remember { mutableLongStateOf(sessionStore.remainingMillis()) }

    var todayUsage by remember { mutableStateOf<List<AppUsageTotal>>(emptyList()) }
    var recentSessions by remember { mutableStateOf<List<UsageSession>>(emptyList()) }

    val appLabelMap = remember(installedApps) {
        installedApps.associate { it.packageName to it.label }
    }

    fun refreshUsage() {
        scope.launch(Dispatchers.IO) {
            val snapshot = usageLogStore.getSnapshot(recentLimit = 30)
            withContext(Dispatchers.Main) {
                todayUsage = snapshot.todayTotals
                recentSessions = snapshot.recentSessions
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isAccessibilityEnabled = ServiceStatusHelper.isAccessibilityServiceEnabled(context)
                isNotificationEnabled = ServiceStatusHelper.isNotificationListenerEnabled(context)
                isBlockingActive = sessionStore.isBlockingActive()
                isStrictActive = sessionStore.isStrictModeActive()
                remainingMillis = sessionStore.remainingMillis()
                selectedPackages = sessionStore.blockedPackages
                refreshUsage()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        val (apps, snapshot) = withContext(Dispatchers.IO) {
            InstalledAppsProvider.loadLaunchableApps(context) to
                usageLogStore.getSnapshot(recentLimit = 30)
        }
        installedApps = apps
        todayUsage = snapshot.todayTotals
        recentSessions = snapshot.recentSessions
    }

    LaunchedEffect(isBlockingActive, isStrictActive) {
        while (isBlockingActive || isStrictActive) {
            val left = sessionStore.remainingMillis()
            remainingMillis = left
            val strictNow = sessionStore.isStrictModeActive()
            val activeNow = sessionStore.isBlockingActive()
            isStrictActive = strictNow
            if (left <= 0L || !activeNow) {
                if (!strictNow) {
                    sessionStore.clearSession()
                }
                isBlockingActive = false
                isStrictActive = false
                break
            }
            delay(1_000L)
        }
    }

    val totalDurationMs = (selectedDurationMinutes * 60_000L).coerceAtLeast(1L)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Column {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    thickness = 1.dp
                )
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp
                ) {
                    AppTab.entries.forEach { tab ->
                        val selected = currentTab == tab
                        NavigationBarItem(
                            selected = selected,
                            onClick = { currentTab = tab },
                            icon = {
                                Box(
                                    modifier = Modifier
                                        .size(width = 22.dp, height = 3.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(
                                            if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                Color.Transparent
                                            }
                                        )
                                )
                            },
                            label = {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                    )
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                indicatorColor = Color.Transparent
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        when (currentTab) {
            AppTab.HOME -> HomeTabContent(
                modifier = Modifier.padding(innerPadding),
                isBlockingActive = isBlockingActive,
                isStrictActive = isStrictActive,
                remainingMillis = remainingMillis,
                totalDurationMs = totalDurationMs,
                selectedAppCount = selectedPackages.size,
                selectedDurationMinutes = selectedDurationMinutes,
                isCustomDurationSelected = isCustomDurationSelected,
                todayUsage = todayUsage,
                appLabelMap = appLabelMap,
                onStartBlocking = {
                    sessionStore.startSession(selectedPackages, selectedDurationMinutes)
                    isBlockingActive = true
                    isStrictActive = false
                    remainingMillis = sessionStore.remainingMillis()
                },
                onStartStrictClick = { showStrictConfirmDialog = true },
                onStopBlocking = {
                    if (sessionStore.clearSession()) {
                        isBlockingActive = false
                        isStrictActive = false
                        remainingMillis = 0L
                    }
                },
                onEditApps = { showAppPickerSheet = true },
                onSelectPreset = { minutes ->
                    selectedDurationMinutes = minutes
                    isCustomDurationSelected = false
                },
                onOpenCustom = { showCustomDialog = true },
                onViewAllUsage = {
                    refreshUsage()
                    currentTab = AppTab.ACTIVITY
                },
                onResetUsage = {
                    usageLogStore.clearAll()
                    refreshUsage()
                }
            )

            AppTab.ACTIVITY -> ActivityTabContent(
                modifier = Modifier.padding(innerPadding),
                todayUsage = todayUsage,
                recentSessions = recentSessions,
                appLabelMap = appLabelMap,
                onClearAll = {
                    usageLogStore.clearAll()
                    refreshUsage()
                }
            )

            AppTab.SETTINGS -> SettingsTabContent(
                modifier = Modifier.padding(innerPadding),
                isAccessibilityEnabled = isAccessibilityEnabled,
                isNotificationEnabled = isNotificationEnabled,
                onOpenAccessibility = { ServiceStatusHelper.openAccessibilitySettings(context) },
                onOpenNotifications = { ServiceStatusHelper.openNotificationListenerSettings(context) }
            )
        }
    }

    if (showAppPickerSheet) {
        AppPickerBottomSheet(
            installedApps = installedApps,
            initialSelected = selectedPackages,
            onDismiss = { showAppPickerSheet = false },
            onDone = { updated ->
                if (sessionStore.saveSelectedPackages(updated)) {
                    selectedPackages = updated
                }
                showAppPickerSheet = false
            }
        )
    }

    if (showCustomDialog) {
        CustomDurationDialog(
            initialMinutes = selectedDurationMinutes,
            onDismiss = { showCustomDialog = false },
            onConfirm = { totalMinutes ->
                selectedDurationMinutes = totalMinutes
                isCustomDurationSelected = DEFAULT_PRESETS.none { it.minutes == totalMinutes }
                showCustomDialog = false
            }
        )
    }

    if (showStrictConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showStrictConfirmDialog = false },
            shape = RoundedCornerShape(20.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Start Strict Mode?") },
            text = {
                Text(
                    "Your session will be locked for ${formatDurationLabel(selectedDurationMinutes)}. " +
                        "The Stop button and edits to blocked apps will be disabled until the timer ends.\n\n" +
                        "Note: On standard Android devices, Accessibility Service can still be " +
                        "toggled manually in System Settings."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        sessionStore.startStrictSession(selectedPackages, selectedDurationMinutes)
                        isBlockingActive = true
                        isStrictActive = true
                        remainingMillis = sessionStore.remainingMillis()
                        showStrictConfirmDialog = false
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text("Lock Session")
                }
            },
            dismissButton = {
                TextButton(onClick = { showStrictConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun HomeTabContent(
    modifier: Modifier,
    isBlockingActive: Boolean,
    isStrictActive: Boolean,
    remainingMillis: Long,
    totalDurationMs: Long,
    selectedAppCount: Int,
    selectedDurationMinutes: Long,
    isCustomDurationSelected: Boolean,
    todayUsage: List<AppUsageTotal>,
    appLabelMap: Map<String, String>,
    onStartBlocking: () -> Unit,
    onStartStrictClick: () -> Unit,
    onStopBlocking: () -> Unit,
    onEditApps: () -> Unit,
    onSelectPreset: (Long) -> Unit,
    onOpenCustom: () -> Unit,
    onViewAllUsage: () -> Unit,
    onResetUsage: () -> Unit
) {
    val canStart = selectedAppCount > 0
    val cs = MaterialTheme.colorScheme

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Brand Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "LocalBlock",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 26.sp,
                            letterSpacing = (-0.5).sp
                        ),
                        color = cs.onBackground
                    )
                    Text(
                        text = "On-device focus shield",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = cs.secondaryContainer,
                    border = BorderStroke(1.dp, cs.outlineVariant)
                ) {
                    Text(
                        text = "100% Local",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = cs.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Hero Focus Card
        item {
            val heroBg = if (isStrictActive) cs.errorContainer else cs.primaryContainer
            val heroContent = if (isStrictActive) cs.onErrorContainer else cs.onPrimaryContainer
            val heroBorder = if (isStrictActive) cs.error.copy(alpha = 0.35f) else cs.outlineVariant

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, heroBorder),
                colors = CardDefaults.cardColors(containerColor = heroBg)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = when {
                                isStrictActive -> "Strict Mode Active"
                                isBlockingActive -> "Focus session active"
                                else -> "Ready to focus"
                            },
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = heroContent
                        )
                        Text(
                            text = when {
                                isStrictActive -> "Controls locked until the timer completes"
                                isBlockingActive -> "Blocking $selectedAppCount selected ${if (selectedAppCount == 1) "app" else "apps"}"
                                else -> "Block distractions and stay productive"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = heroContent.copy(alpha = 0.78f)
                        )
                    }

                    if (isBlockingActive) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = formatCountdown(remainingMillis),
                                style = MaterialTheme.typography.displaySmall.copy(
                                    fontSize = 38.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                    letterSpacing = 0.5.sp
                                ),
                                color = if (isStrictActive) cs.onErrorContainer else cs.primary
                            )
                            val progress = (1f - (remainingMillis.toFloat() / totalDurationMs.toFloat()))
                                .coerceIn(0f, 1f)
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = if (isStrictActive) cs.error else cs.primary,
                                trackColor = cs.surfaceVariant,
                                strokeCap = StrokeCap.Round
                            )
                            if (!isStrictActive) {
                                OutlinedButton(
                                    onClick = onStopBlocking,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, cs.primary)
                                ) {
                                    Text("Stop Session", color = cs.primary)
                                }
                            }
                        }
                    } else {
                        Button(
                            onClick = onStartBlocking,
                            enabled = canStart,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = cs.primary,
                                contentColor = cs.onPrimary,
                                disabledContainerColor = cs.primary.copy(alpha = 0.35f),
                                disabledContentColor = cs.onPrimary.copy(alpha = 0.75f)
                            )
                        ) {
                            Text(
                                text = if (canStart) {
                                    "Start Blocking  ·  ${formatDurationLabel(selectedDurationMinutes)}"
                                } else {
                                    "Select apps to start blocking"
                                },
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        OutlinedButton(
                            onClick = onStartStrictClick,
                            enabled = canStart,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                1.dp,
                                if (canStart) cs.primary else cs.outlineVariant
                            )
                        ) {
                            Text(
                                text = "Strict Mode",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (canStart) cs.primary else cs.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Blocked Apps Summary Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !isStrictActive, onClick = onEditApps),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, cs.outlineVariant),
                colors = CardDefaults.cardColors(containerColor = cs.surface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Blocked Apps",
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.onSurfaceVariant
                        )
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = selectedAppCount.toString(),
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = cs.onSurface
                            )
                            Text(
                                text = if (selectedAppCount == 1) "app selected" else "apps selected",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 3.dp)
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onEditApps,
                        enabled = !isStrictActive,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, cs.outlineVariant),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (isStrictActive) "Locked" else "Edit Apps",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isStrictActive) cs.onSurfaceVariant else cs.primary
                        )
                    }
                }
            }
        }

        // Session Length Card (all 5 presets fit cleanly in one Row without clipping)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, cs.outlineVariant),
                colors = CardDefaults.cardColors(containerColor = cs.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Session Length",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = cs.onSurface
                        )
                        Text(
                            text = formatDurationLabel(selectedDurationMinutes),
                            style = MaterialTheme.typography.labelLarge,
                            color = cs.secondary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DEFAULT_PRESETS.forEach { preset ->
                            val selected = !isCustomDurationSelected && selectedDurationMinutes == preset.minutes
                            DurationChip(
                                label = preset.label,
                                selected = selected,
                                enabled = !isStrictActive,
                                modifier = Modifier.weight(1f),
                                onClick = { onSelectPreset(preset.minutes) }
                            )
                        }
                        DurationChip(
                            label = if (isCustomDurationSelected) {
                                formatDurationLabel(selectedDurationMinutes)
                            } else {
                                "Custom"
                            },
                            selected = isCustomDurationSelected,
                            enabled = !isStrictActive,
                            modifier = Modifier.weight(1.35f),
                            onClick = onOpenCustom
                        )
                    }
                }
            }
        }

        // Usage Today Compact Card
        item {
            val maxDurationMs = remember(todayUsage) {
                todayUsage.maxOfOrNull { it.totalDurationMs }?.coerceAtLeast(1L) ?: 1L
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, cs.outlineVariant),
                colors = CardDefaults.cardColors(containerColor = cs.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Usage Today",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = cs.onSurface
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (todayUsage.isNotEmpty()) {
                                TextButton(
                                    onClick = onResetUsage,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        "Reset",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = cs.onSurfaceVariant
                                    )
                                }
                            }
                            TextButton(
                                onClick = onViewAllUsage,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    "View All",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = cs.secondary
                                )
                            }
                        }
                    }

                    if (todayUsage.isEmpty()) {
                        Text(
                            text = "No foreground app usage recorded today. Enable Accessibility Service in Settings to track.",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    } else {
                        todayUsage.take(3).forEach { entry ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = appLabelMap[entry.packageName] ?: entry.packageName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = cs.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = formatDurationMs(entry.totalDurationMs),
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontWeight = FontWeight.Medium,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = cs.onSurfaceVariant
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { (entry.totalDurationMs.toFloat() / maxDurationMs.toFloat()).coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = cs.primary,
                                    trackColor = cs.surfaceVariant,
                                    strokeCap = StrokeCap.Round
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DurationChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = if (selected) cs.secondaryContainer else cs.surfaceVariant,
        border = if (selected) BorderStroke(1.dp, cs.primary.copy(alpha = 0.4f)) else null
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (selected) cs.onSecondaryContainer else cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}

@Composable
private fun ActivityTabContent(
    modifier: Modifier,
    todayUsage: List<AppUsageTotal>,
    recentSessions: List<UsageSession>,
    appLabelMap: Map<String, String>,
    onClearAll: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.US) }
    val maxDurationMs = remember(todayUsage) {
        todayUsage.maxOfOrNull { it.totalDurationMs }?.coerceAtLeast(1L) ?: 1L
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Activity",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = cs.onBackground
                    )
                    Text(
                        text = "Today's local app usage",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
                if (todayUsage.isNotEmpty() || recentSessions.isNotEmpty()) {
                    TextButton(onClick = onClearAll) {
                        Text("Reset", color = cs.secondary)
                    }
                }
            }
        }

        item {
            Text(
                text = "Today's Totals",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = cs.onBackground
            )
        }

        if (todayUsage.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, cs.outlineVariant),
                    colors = CardDefaults.cardColors(containerColor = cs.surface)
                ) {
                    Text(
                        text = "No usage recorded today yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(todayUsage, key = { "total_${it.packageName}" }) { total ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, cs.outlineVariant),
                    colors = CardDefaults.cardColors(containerColor = cs.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = appLabelMap[total.packageName] ?: total.packageName,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = cs.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = formatDurationMs(total.totalDurationMs),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = cs.primary
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (total.totalDurationMs.toFloat() / maxDurationMs.toFloat()).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = cs.primary,
                            trackColor = cs.surfaceVariant,
                            strokeCap = StrokeCap.Round
                        )
                    }
                }
            }
        }

        if (recentSessions.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Recent Sessions",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = cs.onBackground
                )
            }
            items(recentSessions) { session ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${timeFormat.format(Date(session.startEpochMs))}  ·  ${appLabelMap[session.packageName] ?: session.packageName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = formatDurationMs(session.durationMs),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.Medium,
                            fontFeatureSettings = "tnum"
                        ),
                        color = cs.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsTabContent(
    modifier: Modifier,
    isAccessibilityEnabled: Boolean,
    isNotificationEnabled: Boolean,
    onOpenAccessibility: () -> Unit,
    onOpenNotifications: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = cs.onBackground
                )
                Text(
                    text = "Manage on-device protection services",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, cs.outlineVariant),
                colors = CardDefaults.cardColors(containerColor = cs.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Protection Services",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = cs.onSurface
                    )

                    PermissionRow(
                        title = "Accessibility Service",
                        subtitle = "Blocks opening selected apps and logs local usage",
                        isActive = isAccessibilityEnabled,
                        onClick = onOpenAccessibility
                    )

                    HorizontalDivider(color = cs.outlineVariant, thickness = 1.dp)

                    PermissionRow(
                        title = "Notification Listener",
                        subtitle = "Silences notifications from blocked apps",
                        isActive = isNotificationEnabled,
                        onClick = onOpenNotifications
                    )
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, cs.outlineVariant),
                colors = CardDefaults.cardColors(containerColor = cs.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Privacy & Strict Mode",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = cs.onSurface
                    )
                    Text(
                        text = "LocalBlock runs 100% locally with no accounts, analytics, or internet permissions. " +
                            "Strict Mode locks session controls in-app until the timer ends; Android System Settings " +
                            "can still toggle Accessibility manually.",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    subtitle: String,
    isActive: Boolean,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = cs.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Surface(
            modifier = Modifier.clickable(onClick = onClick),
            shape = RoundedCornerShape(8.dp),
            color = if (isActive) cs.secondaryContainer else cs.surfaceVariant,
            border = BorderStroke(1.dp, cs.outlineVariant)
        ) {
            Text(
                text = if (isActive) "Active" else "Enable",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (isActive) cs.onSecondaryContainer else cs.onSurface,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppPickerBottomSheet(
    installedApps: List<LaunchableApp>,
    initialSelected: Set<String>,
    onDismiss: () -> Unit,
    onDone: (Set<String>) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draftSelected by remember(initialSelected) { mutableStateOf(initialSelected) }
    var searchQuery by remember { mutableStateOf("") }

    val filteredApps = remember(installedApps, searchQuery) {
        if (searchQuery.isBlank()) {
            installedApps
        } else {
            val q = searchQuery.trim().lowercase()
            installedApps.filter {
                it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = cs.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Select Apps",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = cs.onBackground
                    )
                    Text(
                        text = "${draftSelected.size} selected",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.secondary
                    )
                }
                Button(
                    onClick = { onDone(draftSelected) },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = cs.primary,
                        contentColor = cs.onPrimary
                    )
                ) {
                    Text("Done")
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search installed apps...") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filteredApps, key = { it.packageName }) { app ->
                    val checked = app.packageName in draftSelected
                    AppToggleCard(
                        app = app,
                        checked = checked,
                        onToggle = {
                            draftSelected = if (checked) {
                                draftSelected - app.packageName
                            } else {
                                draftSelected + app.packageName
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AppToggleCard(
    app: LaunchableApp,
    checked: Boolean,
    onToggle: () -> Unit
) {
    val cs = MaterialTheme.colorScheme

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (checked) cs.primary.copy(alpha = 0.45f) else cs.outlineVariant),
        colors = CardDefaults.cardColors(
            containerColor = if (checked) cs.primaryContainer else cs.surface
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                bitmap = app.icon,
                contentDescription = app.label,
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.label,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = app.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = checked,
                onCheckedChange = { onToggle() },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = cs.onPrimary,
                    checkedTrackColor = cs.primary
                )
            )
        }
    }
}

@Composable
private fun CustomDurationDialog(
    initialMinutes: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var hoursText by remember { mutableStateOf((initialMinutes / 60L).toString()) }
    var minutesText by remember { mutableStateOf((initialMinutes % 60L).toString()) }

    val hours = hoursText.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
    val minutes = minutesText.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
    val totalMinutes = (hours * 60L) + minutes

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = cs.surface,
        title = { Text("Custom Duration") },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = hoursText,
                    onValueChange = { if (it.length <= 3) hoursText = it.filter(Char::isDigit) },
                    label = { Text("Hours") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                )
                OutlinedTextField(
                    value = minutesText,
                    onValueChange = { if (it.length <= 3) minutesText = it.filter(Char::isDigit) },
                    label = { Text("Minutes") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(totalMinutes.coerceAtLeast(1L)) },
                enabled = totalMinutes > 0L
            ) {
                Text("Set", color = cs.primary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

private fun formatCountdown(remainingMs: Long): String {
    val totalSeconds = (remainingMs / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
}

private fun formatDurationLabel(minutes: Long): String {
    val h = minutes / 60L
    val m = minutes % 60L
    return when {
        h > 0 && m > 0 -> "${h}h ${m}m"
        h > 0 -> "${h}h"
        else -> "${m}m"
    }
}

private fun formatDurationMs(durationMs: Long): String {
    val totalMinutes = durationMs / 60_000L
    val seconds = (durationMs % 60_000L) / 1_000L
    return if (totalMinutes >= 60L) {
        "${totalMinutes / 60L}h ${totalMinutes % 60L}m"
    } else if (totalMinutes > 0L) {
        "${totalMinutes}m ${seconds}s"
    } else {
        "${seconds}s"
    }
}
