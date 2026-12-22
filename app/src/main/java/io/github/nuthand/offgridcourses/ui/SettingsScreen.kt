/*  Copyright (C) 2026 OffGrid Courses contributors

    This file is part of OffGrid Courses.

    OffGrid Courses is free software: you can redistribute it and/or modify
    it under the terms of the GNU Affero General Public License as published
    by the Free Software Foundation, either version 3 of the License, or
    (at your option) any later version.

    OffGrid Courses is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU Affero General Public License for more details.

    You should have received a copy of the GNU Affero General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>. */
package io.github.nuthand.offgridcourses.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.nuthand.offgridcourses.Phase
import io.github.nuthand.offgridcourses.R
import io.github.nuthand.offgridcourses.UiState
import io.github.nuthand.offgridcourses.ui.theme.Forest
import io.github.nuthand.offgridcourses.ui.theme.Ok
import io.github.nuthand.offgridcourses.ui.theme.Warn

/** What the settings screen can do. */
class SettingsActions(
    val onBack: () -> Unit,
    val onChooseWatch: () -> Unit,
    val onConnect: () -> Unit,
    val onDisconnect: () -> Unit,
    val onOpenProfiles: () -> Unit,
    val onSetDebugLog: (Boolean) -> Unit,
    val onSetUnits: (UnitChoice) -> Unit,
    val onShareLog: () -> Unit,
)

/** Settings as one list: the watch, pacing profiles, the log and about. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(state: UiState, actions: SettingsActions) {
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
        ) {
            Heading(stringResource(R.string.settings_watch))
            Group {
                val watch = state.watch
                SettingRow(
                    icon = AppIcons.Watch,
                    title = watch?.name ?: stringResource(R.string.home_choose_watch),
                    subtitle = if (watch != null) phaseLabel(state.phase) else null,
                    dot = if (watch != null) phaseColor(state.phase) else null,
                    subtitleWarn = state.phase == Phase.FAILED,
                    chevron = true,
                    onClick = actions.onChooseWatch,
                )
                if (watch != null && state.hasPermission && state.bluetoothOn) {
                    RowDivider()
                    val busy = state.phase == Phase.CONNECTING || state.phase == Phase.WAITING || state.phase == Phase.HANDSHAKE
                    SettingRow(
                        icon = when {
                            busy -> Icons.Filled.Close
                            state.phase == Phase.READY -> AppIcons.LinkOff
                            else -> Icons.Filled.Refresh
                        },
                        title = stringResource(
                            when {
                                busy -> R.string.home_cancel
                                state.phase == Phase.READY -> R.string.home_disconnect
                                else -> R.string.home_test_connection
                            },
                        ),
                        subtitle = if (state.phase == Phase.FAILED) failureText(state.phaseDetail) else null,
                        subtitleWarn = true,
                        busy = busy,
                        onClick = if (busy || state.phase == Phase.READY) actions.onDisconnect else actions.onConnect,
                    )
                }
                if (state.report?.info != null) {
                    RowDivider()
                    SettingRow(
                        icon = Icons.Filled.Info,
                        title = stringResource(R.string.settings_watch_details),
                        chevron = true,
                        onClick = { sheet = Sheet.WATCH },
                    )
                }
            }

            Heading(stringResource(R.string.settings_routes))
            Group {
                SettingRow(
                    icon = AppIcons.Route,
                    title = stringResource(R.string.pacing_profiles),
                    subtitle = pluralStringResource(R.plurals.n_profiles, state.profiles.size, state.profiles.size),
                    chevron = true,
                    onClick = actions.onOpenProfiles,
                )
                RowDivider()
                SettingRow(
                    icon = AppIcons.Ruler,
                    title = stringResource(R.string.settings_units),
                    subtitle = unitChoiceLabel(state.units) + " · " + unitExample(state.units),
                    chevron = true,
                    onClick = { sheet = Sheet.UNITS },
                )
            }

            Heading(stringResource(R.string.settings_help))
            Group {
                SettingRow(
                    icon = Icons.Filled.Build,
                    title = stringResource(R.string.settings_debug_log),
                    onClick = { actions.onSetDebugLog(!state.debugLog) },
                    trailing = { Switch(checked = state.debugLog, onCheckedChange = actions.onSetDebugLog) },
                )
                RowDivider()
                SettingRow(icon = Icons.Filled.Share, title = stringResource(R.string.log_share), onClick = actions.onShareLog)
            }

            Heading(stringResource(R.string.settings_about))
            Group {
                SettingRow(
                    icon = Icons.Filled.Info,
                    title = stringResource(R.string.about_title, appVersion()),
                    subtitle = stringResource(R.string.about_line),
                    chevron = true,
                    onClick = { sheet = Sheet.ABOUT },
                )
            }
        }
    }

    sheet?.let { which ->
        ModalBottomSheet(
            onDismissRequest = { sheet = null },
            sheetState = rememberBottomSheetState(
                initialValue = SheetValue.Hidden,
                enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
            ),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, bottom = 24.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (which) {
                    Sheet.WATCH -> state.report?.let { WatchDetails(it) }
                    Sheet.ABOUT -> About()
                    Sheet.UNITS -> UnitsChoice(state.units) {
                        actions.onSetUnits(it)
                        sheet = null
                    }
                }
            }
        }
    }
}

private enum class Sheet { WATCH, ABOUT, UNITS }

@Composable
private fun unitChoiceLabel(choice: UnitChoice): String =
    stringResource(if (choice == UnitChoice.IMPERIAL) R.string.units_imperial else R.string.units_metric)

/** "km, m" or "mi, ft". */
private fun unitExample(choice: UnitChoice): String = if (choice == UnitChoice.IMPERIAL) "mi, ft" else "km, m"

/** Metric or Imperial, each with the units it shows. */
@Composable
private fun UnitsChoice(current: UnitChoice, onPick: (UnitChoice) -> Unit) {
    Text(stringResource(R.string.settings_units), style = MaterialTheme.typography.titleLarge)
    Column(Modifier.selectableGroup()) {
        UnitChoice.values().forEach { choice ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .selectable(selected = choice == current, role = Role.RadioButton, onClick = { onPick(choice) }),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = choice == current, onClick = null)
                Column(Modifier.padding(start = 16.dp)) {
                    Text(unitChoiceLabel(choice), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        unitExample(choice),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun appVersion(): String {
    val context = LocalContext.current
    return try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
    } catch (e: Exception) {
        "?"
    }
}

@Composable
private fun About() {
    // The app icon as on the home screen, with the name and below it the version beside it.
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(
            Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Forest),
        ) {
            Image(
                painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Column {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(R.string.about_version, appVersion()),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    InfoRow(stringResource(R.string.about_licence), "AGPL-3.0-or-later")
    InfoRow(stringResource(R.string.about_source), "github.com/nuthand/OffGridCourses")
    Text(stringResource(R.string.about_credit), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun phaseLabel(phase: Phase): String = stringResource(
    when (phase) {
        // Not connected is the normal state: the app connects when sending, and closes the
        // connection when it leaves the screen.
        Phase.IDLE, Phase.DISCONNECTED -> R.string.state_idle
        Phase.CONNECTING -> R.string.state_connecting
        Phase.WAITING -> R.string.state_waiting
        Phase.HANDSHAKE -> R.string.state_handshake
        Phase.READY -> R.string.state_ready
        Phase.FAILED -> R.string.state_failed
    },
)

@Composable
private fun phaseColor(phase: Phase) = when (phase) {
    Phase.READY -> Ok
    Phase.FAILED -> Warn
    Phase.CONNECTING, Phase.WAITING, Phase.HANDSHAKE -> MaterialTheme.colorScheme.tertiary
    else -> MaterialTheme.colorScheme.outline
}

@Composable
private fun Heading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 20.dp, bottom = 8.dp),
    )
}

@Composable
private fun Group(content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 4.dp)) { content() }
    }
}

@Composable
private fun RowDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(start = 56.dp, end = 16.dp))
}

/** One line of the list: icon, title with an optional line under it, and a chevron or a control. */
@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    dot: Color? = null,
    chevron: Boolean = false,
    busy: Boolean = false,
    subtitleWarn: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (busy) {
            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            }
        } else {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(Modifier.weight(1f).padding(start = 16.dp, end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (dot != null) {
                        Box(Modifier.size(8.dp).background(dot, CircleShape))
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = if (subtitleWarn) Warn else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (trailing != null) trailing()
        if (chevron) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
