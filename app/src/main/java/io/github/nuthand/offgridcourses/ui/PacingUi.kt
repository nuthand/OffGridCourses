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

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nuthand.offgridcourses.R
import io.github.nuthand.offgridcourses.UiState
import io.github.nuthand.offgridcourses.course.PacingProfile
import io.github.nuthand.offgridcourses.ui.theme.Warn
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.floor
import kotlin.math.roundToLong

// ---- shared ----

private val STANDARD_NAMES = mapOf(
    PacingProfile.FLAT to R.string.pace_FLAT,
    PacingProfile.DAV to R.string.pace_DAV,
    PacingProfile.SAC to R.string.pace_SAC,
    PacingProfile.SKI to R.string.pace_SKI,
    PacingProfile.CUSTOM to R.string.pace_CUSTOM,
)

/** The name the user gave a profile, or the app's own name for a standard one. */
@Composable
internal fun profileName(profile: PacingProfile): String =
    profile.name ?: STANDARD_NAMES[profile.id]?.let { stringResource(it) } ?: profile.id

/** "4", "4.5": no decimal when there is none. */
private fun formatSpeed(v: Double): String =
    if (v == floor(v)) v.toInt().toString() else String.format(Locale.getDefault(), "%.1f", v)

/** "1,000" in the user's own notation. */
private fun formatWhole(n: Int): String = NumberFormat.getIntegerInstance().format(n)

/** Speed on the flat in the units shown: km/h, or mph to one decimal. */
private fun Units.speed(kmh: Double): Double =
    if (imperial) Math.round(kmh * 1000 / Units.M_PER_MI * 10) / 10.0 else kmh

/** Metres up or down per hour in the units shown: m/h, or feet per hour to the nearest ten. */
private fun Units.rate(metresPerHour: Int): Int =
    if (imperial) (Math.round(metresPerHour / Units.M_PER_FT / 10) * 10).toInt() else metresPerHour

@Composable
private fun speedUnit(units: Units): String = stringResource(if (units.imperial) R.string.unit_mph else R.string.unit_kmh)

@Composable
private fun rateUnit(units: Units): String = stringResource(if (units.imperial) R.string.unit_ft_per_h else R.string.unit_m_per_h)

/** "4 km/h · ↑ 300 · ↓ 500 m/h · 10 min/h breaks", or "5 km/h · elevation ignored". */
@Composable
internal fun profileSummary(profile: PacingProfile): String {
    val units = LocalUnits.current
    val speed = formatSpeed(units.speed(profile.kmPerHour)) + "\u00A0" + speedUnit(units)
    val base = if (profile.countClimb) {
        stringResource(
            R.string.pacing_summary_climb, speed, formatWhole(units.rate(profile.upPerHour)),
            formatWhole(units.rate(profile.downPerHour)) + "\u00A0" + rateUnit(units),
        )
    } else {
        stringResource(R.string.pacing_summary_flat, speed)
    }
    return if (profile.breakMinutes > 0) stringResource(R.string.pacing_summary_breaks, base, profile.breakMinutes) else base
}

// ---- the list ----

/** What the profile screens can do. */
class PacingActions(
    val onBack: () -> Unit,
    val onOpen: (String?) -> Unit,
    val onSave: (PacingProfile) -> Unit,
    val onRemove: (String) -> Unit,
    val onReset: () -> Unit,
    val newId: () -> String,
)

/** All pacing profiles; tap one to change it, Add profile for a new one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PacingProfilesScreen(state: UiState, actions: PacingActions) {
    var menuOpen by remember { mutableStateOf(false) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.pacing_profiles)) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.more_options))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.pacing_reset)) },
                            onClick = {
                                menuOpen = false
                                actions.onReset()
                            },
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { actions.onOpen(null) },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.pacing_add)) },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
        ) {
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(vertical = 4.dp)) {
                    state.profiles.forEachIndexed { i, profile ->
                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 64.dp)
                                .clickable { actions.onOpen(profile.id) }
                                .padding(start = 20.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(profileName(profile), style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    profileSummary(profile),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---- the editor ----

/** A number in a box, as typed; null when it is not a number in the range. */
private fun parse(text: String, min: Double, max: Double): Double? =
    text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it in min..max }

private fun numberText(v: Double): String =
    if (v == floor(v)) v.toInt().toString() else String.format(Locale.getDefault(), "%.1f", v)

/**
 * Adding or changing a profile, full screen: name, speed on the flat, whether climbing counts
 * with metres up and down per hour, and breaks per hour. An example route shows the result.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PacingProfileEditScreen(state: UiState, actions: PacingActions) {
    val editing = state.editingProfileId?.let { id -> state.profiles.firstOrNull { it.id == id } }
    val standardName = editing?.let { STANDARD_NAMES[it.id] }?.let { stringResource(it) }
    var name by rememberSaveable(editing?.id) { mutableStateOf(editing?.let { it.name ?: standardName } ?: "") }
    // The boxes show the units the user reads in; the profile itself stays metric. A figure that
    // was not changed keeps its exact metric value, so opening and saving never shifts it.
    val units = LocalUnits.current
    val startKmh = editing?.kmPerHour ?: 4.0
    val startUp = editing?.upPerHour ?: 300
    val startDown = editing?.downPerHour ?: 500
    val kmhText = numberText(units.speed(startKmh))
    val upText = units.rate(startUp).toString()
    val downText = units.rate(startDown).toString()
    var kmh by key(units.imperial) { rememberSaveable(editing?.id) { mutableStateOf(kmhText) } }
    var climb by rememberSaveable(editing?.id) { mutableStateOf(editing?.countClimb ?: true) }
    var up by key(units.imperial) { rememberSaveable(editing?.id) { mutableStateOf(upText) } }
    var down by key(units.imperial) { rememberSaveable(editing?.id) { mutableStateOf(downText) } }
    var breaks by rememberSaveable(editing?.id) { mutableStateOf((editing?.breakMinutes ?: 0).toString()) }

    val toKmh = if (units.imperial) Units.M_PER_MI / 1000 else 1.0
    val toMetres = if (units.imperial) Units.M_PER_FT else 1.0
    val kmhValue = if (kmh == kmhText) startKmh else parse(kmh, PacingProfile.MIN_KMH / toKmh, PacingProfile.MAX_KMH / toKmh)?.times(toKmh)
    val upValue = if (up == upText) startUp.toDouble()
        else parse(up, PacingProfile.MIN_UP / toMetres, PacingProfile.MAX_UP / toMetres)?.times(toMetres)
    val downValue = if (down == downText) startDown.toDouble()
        else parse(down, PacingProfile.MIN_DOWN / toMetres, PacingProfile.MAX_DOWN / toMetres)?.times(toMetres)
    val breaksValue = parse(breaks.ifBlank { "0" }, 0.0, PacingProfile.MAX_BREAKS.toDouble())
    val valid = name.isNotBlank() && kmhValue != null && breaksValue != null && (!climb || (upValue != null && downValue != null))

    fun build(): PacingProfile? {
        if (!valid) return null
        // A standard profile keeps the app's own (translated) name unless it was changed.
        val ownName = name.trim().takeIf { it != standardName }
        return PacingProfile(
            editing?.id ?: actions.newId(), ownName, kmhValue, climb,
            (upValue ?: editing?.upPerHour?.toDouble() ?: 300.0).roundToLong().toInt(),
            (downValue ?: editing?.downPerHour?.toDouble() ?: 500.0).roundToLong().toInt(),
            breaksValue.roundToLong().toInt(),
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (editing != null) R.string.pacing_edit else R.string.pacing_new)) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.home_cancel))
                    }
                },
                actions = {
                    Button(
                        onClick = { build()?.let(actions.onSave) },
                        enabled = valid,
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        modifier = Modifier.padding(end = 8.dp),
                    ) { Text(stringResource(R.string.waypoint_save)) }
                },
            )
        },
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text(stringResource(R.string.pacing_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                NumberBox(kmh, { kmh = it }, R.string.pacing_flat, speedUnit(units), decimals = true, valid = kmhValue != null)
                Row(Modifier.heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.pacing_climb), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Switch(checked = climb, onCheckedChange = { climb = it })
                }
                if (climb) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        NumberBox(up, { up = it }, R.string.pacing_up, rateUnit(units), valid = upValue != null, modifier = Modifier.weight(1f))
                        NumberBox(down, { down = it }, R.string.pacing_down, rateUnit(units), valid = downValue != null, modifier = Modifier.weight(1f))
                    }
                }
                NumberBox(breaks, { breaks = it }, R.string.pacing_breaks, stringResource(R.string.unit_min_per_h), valid = breaksValue != null)

                // The result on an example route, so the figures mean something.
                build()?.let { p ->
                    // 10 km with 1,000 m up, or 6 mi with 3,000 ft up.
                    val distance = if (units.imperial) 6 * Units.M_PER_MI else 10000.0
                    val ascent = if (!climb) 0.0 else if (units.imperial) 3000 * Units.M_PER_FT else 1000.0
                    val distanceText = if (units.imperial) "6\u00A0mi" else "10\u00A0km"
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.Route, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            if (climb) {
                                stringResource(R.string.pacing_example_climb, distanceText, formatWhole(if (units.imperial) 3000 else 1000) + "\u00A0" + units.heightUnit)
                            } else {
                                distanceText
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f).padding(start = 12.dp),
                        )
                        Text(
                            "${formatDuration(p.seconds(distance, ascent, 0.0).roundToLong())}\u00A0h",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                if (editing != null && state.profiles.size > 1) {
                    // At the bottom, away from the fields; on a short screen it scrolls with them.
                    Spacer(Modifier.weight(1f))
                    TextButton(
                        onClick = { actions.onRemove(editing.id) },
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier.offset(x = (-12).dp),
                    ) {
                        Icon(Icons.Outlined.Delete, contentDescription = null, tint = Warn, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.pacing_remove), color = Warn)
                    }
                }
            }
        }
    }
}

@Composable
private fun NumberBox(
    value: String,
    onChange: (String) -> Unit,
    label: Int,
    unit: String,
    valid: Boolean,
    modifier: Modifier = Modifier.fillMaxWidth(),
    decimals: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { typed -> onChange(typed.filter { it.isDigit() || (decimals && (it == '.' || it == ',')) }) },
        label = { Text(stringResource(label), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        suffix = { Text(unit) },
        isError = !valid,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimals) KeyboardType.Decimal else KeyboardType.Number),
        modifier = modifier,
    )
}
