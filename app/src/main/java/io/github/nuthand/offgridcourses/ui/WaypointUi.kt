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

import android.content.ClipboardManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldLabelPosition
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nuthand.offgridcourses.R
import io.github.nuthand.offgridcourses.UiState
import io.github.nuthand.offgridcourses.WaypointDraft
import io.github.nuthand.offgridcourses.course.Coordinates
import io.github.nuthand.offgridcourses.course.CourseBuilder
import io.github.nuthand.offgridcourses.gpx.GeoUri
import io.github.nuthand.offgridcourses.ui.theme.Warn
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.launch

/** What the waypoint editor can do. */
class WaypointActions(
    val onAdd: (name: String?, lat: Double, lon: Double, elevation: Double) -> Unit,
    val onUpdate: (id: Long, name: String?, lat: Double, lon: Double, elevation: Double, alsoSaved: Boolean) -> Unit,
    val onRemove: (Long) -> Unit,
    val onClose: (saved: Boolean) -> Unit,
    val onSetFormat: (Coordinates.Format) -> Unit,
    val nextName: () -> String,
    /** The route a waypoint lies on, by name, or null. */
    val routeOf: (Long) -> String?,
)

/** "47.43013° N · 11.53552° E", as the app shows a position; no comma, as some regions use one in numbers. */
internal fun formatPosition(lat: Double, lon: Double): String = String.format(
    Locale.getDefault(), "%.5f° %s · %.5f° %s",
    abs(lat), if (lat >= 0) "N" else "S", abs(lon), if (lon >= 0) "E" else "W",
)

/** Text cut to what the watch keeps of a waypoint's name, without splitting a character. */
private fun limitName(typed: String): String =
    if (typed.toByteArray(StandardCharsets.UTF_8).size > CourseBuilder.MAX_WAYPOINT_NAME_BYTES) {
        CourseBuilder.shorten(typed, CourseBuilder.MAX_WAYPOINT_NAME_BYTES)
    } else {
        typed
    }

@Composable
private fun NameInput(value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(limitName(it)) },
        label = { Text(stringResource(R.string.waypoint_name)) },
        // The count only near the limit; what is in the field is what the watch keeps.
        supportingText = value.toByteArray(StandardCharsets.UTF_8).size.let { bytes ->
            if (bytes >= CourseBuilder.MAX_WAYPOINT_NAME_BYTES - 4) {
                { Text("$bytes / ${CourseBuilder.MAX_WAYPOINT_NAME_BYTES}") }
            } else {
                null
            }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier.fillMaxWidth(),
    )
}

private val FORMAT_LABELS = mapOf(
    Coordinates.Format.DECIMAL to R.string.waypoint_format_decimal,
    Coordinates.Format.DEG_MIN to R.string.waypoint_format_deg_min,
    Coordinates.Format.DEG_MIN_SEC to R.string.waypoint_format_deg_min_sec,
    Coordinates.Format.SWISS to R.string.waypoint_format_swiss,
)

/** Keeps the boxes when Android makes the screen anew, for example after turning the phone. */
private val PartsSaver = Saver<Coordinates.Parts, ArrayList<String>>(
    save = { ArrayList(listOf(it.latHemi, it.lonHemi) + it.a + it.b) },
    restore = { v ->
        val boxes = (v.size - 2) / 2
        Coordinates.Parts(v[0], v[1], v.subList(2, 2 + boxes).toTypedArray(), v.subList(2 + boxes, v.size).toTypedArray())
    },
)

/** The same for a position, or none. */
private val PositionSaver = Saver<Coordinates.LatLon?, DoubleArray>(
    save = { if (it == null) doubleArrayOf() else doubleArrayOf(it.latitude, it.longitude) },
    restore = { if (it.size == 2) Coordinates.LatLon.of(it[0], it[1]) else null },
)

/** A copy of the boxes with one box changed: coordinate 0 is latitude (or east), 1 longitude (or north). */
private fun Coordinates.Parts.with(coordinate: Int, box: Int, value: String): Coordinates.Parts {
    val a = this.a.copyOf()
    val b = this.b.copyOf()
    if (coordinate == 0) a[box] = value else b[box] = value
    return Coordinates.Parts(latHemi, lonHemi, a, b)
}

/**
 * Whether typing in an integer box is finished, so the cursor can move on: when one more digit
 * could not give a valid value (47 for latitude, 12 for longitude needs a tap on the next box).
 */
private fun boxFull(format: Coordinates.Format, coordinate: Int, box: Int, text: String): Boolean {
    if (format == Coordinates.Format.SWISS) {
        return coordinate == 0 && text.count { it.isDigit() } >= 7
    }
    val v = text.toIntOrNull() ?: return false
    val max = if (box == 0) (if (coordinate == 0) 90 else 180) else 59
    return v * 10 > max
}

/**
 * One coordinate box. Tapping it selects what is in it, so typing replaces the value; the tap
 * that gives the focus would otherwise put the cursor where the finger was.
 */
/**
 * What a box expects, shown in grey while it is empty: zeros with the usual decimals, or for
 * the Swiss grid a 7-digit LV95 figure (east 2600000, north 1200000, the grid's origin).
 */
private fun coordinateHint(format: Coordinates.Format, coordinate: Int, box: Int): String = when (format) {
    Coordinates.Format.DECIMAL -> "0.000000"
    Coordinates.Format.DEG_MIN -> if (box == 0) "0" else "0.000"
    Coordinates.Format.DEG_MIN_SEC -> if (box == 2) "0.00" else "0"
    Coordinates.Format.SWISS -> if (coordinate == 0) "2600000" else "1200000"
}

@Composable
private fun CoordinateBox(
    value: String,
    onValueChange: (String) -> Unit,
    suffix: String,
    hint: String,
    keyboard: KeyboardType,
    last: Boolean,
    modifier: Modifier,
) {
    var field by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    var selectAll by remember { mutableStateOf(false) }
    if (field.text != value) {
        field = TextFieldValue(value, TextRange(value.length))
    }
    OutlinedTextField(
        value = field,
        onValueChange = { new ->
            field = if (selectAll && new.text == field.text) {
                // The tap's cursor placement right after gaining focus: keep everything selected.
                selectAll = false
                new.copy(selection = TextRange(0, new.text.length))
            } else {
                selectAll = false
                new
            }
            if (new.text != value) onValueChange(new.text)
        },
        suffix = { Text(suffix) },
        // The expected form in grey, gone as soon as you type; an empty box stays empty.
        placeholder = { Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = if (last) ImeAction.Done else ImeAction.Next),
        modifier = modifier.onFocusChanged {
            if (it.isFocused) {
                field = field.copy(selection = TextRange(0, field.text.length))
                selectAll = true
            } else {
                // Leaving the box: clear its selection, so only the box being typed in shows one.
                field = field.copy(selection = TextRange(field.text.length))
                selectAll = false
            }
        },
    )
}

/**
 * Adding or editing a waypoint, full screen: the format (decimal degrees, degrees and minutes
 * as Garmin shows them, degrees, minutes and seconds as AlpineQuest shows them, or the Swiss
 * grid), a box per part with the number pad, N/S and E/W buttons, then name and height. Paste
 * coordinates, a button at the top shown while the clipboard holds text, recognises copied
 * coordinates, and a geo: link in copied text with its name; a whole position pasted into one box
 * is recognised the same way. The position found shows under the boxes as they are typed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WaypointEditorScreen(state: UiState, actions: WaypointActions) {
    val editing: WaypointDraft? = state.editingId?.let { id -> state.waypoints.firstOrNull { it.id == id } }
    val initialFormat = state.coordinateFormat
    // Kept here while the editor is open; the view model only remembers the format for next time.
    var format by rememberSaveable(editing?.id) { mutableStateOf(initialFormat) }
    var parts by rememberSaveable(editing?.id, stateSaver = PartsSaver) {
        mutableStateOf(
            if (editing != null) Coordinates.toParts(initialFormat, editing.latitude, editing.longitude)
            else Coordinates.Parts.empty(initialFormat),
        )
    }
    // The exact position the boxes were filled from (editing, Paste, a format switch). As long as
    // no box is changed it is used as it is, so switching formats back and forth loses nothing,
    // also outside the Swiss grid's area.
    var carried by rememberSaveable(editing?.id, stateSaver = PositionSaver) { mutableStateOf(editing?.let { Coordinates.LatLon.of(it.latitude, it.longitude) }) }
    var edited by rememberSaveable(editing?.id) { mutableStateOf(false) }
    var name by rememberSaveable(editing?.id) { mutableStateOf(editing?.name ?: actions.nextName()) }
    // The height box uses the state-based text field: only that one can keep its label up in
    // the frame while empty, with the "m" (or "ft") hint showing. It is typed in the units shown;
    // a height that was not changed keeps its exact value in metres.
    val units = LocalUnits.current
    val heightText = editing?.elevation?.takeIf { !it.isNaN() }?.let { units.heightInput(it) } ?: ""
    // Kept per unit system: what was typed in metres means something else in feet.
    val heightState = key(units.imperial) {
        rememberSaveable(editing?.id, saver = TextFieldState.Saver) { TextFieldState(heightText) }
    }
    val height = heightState.text.toString()
    var alsoSaved by rememberSaveable(editing?.id) { mutableStateOf(editing?.alsoSaved ?: false) }
    var pasteFailed by remember { mutableStateOf(false) }
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    // Whether the clipboard holds text, from its description only: reading the text itself would
    // make Android show its "pasted from clipboard" notice. Checked again when the screen gets
    // the focus back, as the text may have been copied in another app meanwhile.
    val context = LocalContext.current
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    val clipboardManager = remember { context.getSystemService(ClipboardManager::class.java) }
    var clipHasText by remember { mutableStateOf(clipboardManager.holdsText()) }
    DisposableEffect(clipboardManager) {
        val listener = ClipboardManager.OnPrimaryClipChangedListener { clipHasText = clipboardManager.holdsText() }
        clipboardManager?.addPrimaryClipChangedListener(listener)
        onDispose { clipboardManager?.removePrimaryClipChangedListener(listener) }
    }
    LaunchedEffect(windowFocused) {
        if (windowFocused) clipHasText = clipboardManager.holdsText()
    }
    val typed = Coordinates.fromParts(format, parts)
    val kept = carried
    val position = if (!edited && kept != null) kept else typed
    val anyTyped = (parts.a + parts.b).any { it.isNotBlank() }
    val outsideSwiss = format == Coordinates.Format.SWISS && position != null && run {
        val en = Coordinates.wgs84ToSwiss(position.latitude, position.longitude)
        !Coordinates.plausibleSwiss(en[0], en[1])
    }
    val heightValue = if (editing != null && height == heightText) editing.elevation
        else height.trim().replace(',', '.').toDoubleOrNull()?.let(units::heightToMetres)
    val heightOk = height.isBlank() || (heightValue != null && heightValue in -500.0..9000.0)
    val routeName = editing?.let { actions.routeOf(it.id) }

    // Boxes in typing order: latitude (or east), then longitude (or north).
    val count = Coordinates.boxes(format)
    val focus = remember(format) { List(count * 2) { FocusRequester() } }

    fun fill(f: Coordinates.Format, p: Coordinates.LatLon) {
        parts = Coordinates.toParts(f, p.latitude, p.longitude)
        carried = p
        edited = false
    }

    /**
     * Fills in what [text] holds: a geo: link (with its name and height) or coordinates in any of
     * the formats. False when neither is found; nothing changes then.
     */
    fun applyPasted(text: String?): Boolean {
        val link = GeoUri.fromText(text)
        if (link != null) {
            fill(format, Coordinates.LatLon.of(link.point.latitude, link.point.longitude))
            link.name?.let { name = limitName(it) }
            if (!link.point.elevation.isNaN()) {
                heightState.setTextAndPlaceCursorAtEnd(units.heightInput(link.point.elevation))
            }
            return true
        }
        val detected = Coordinates.detect(text) ?: return false
        parts = detected.parts
        carried = detected.position
        edited = false
        if (detected.format != format) {
            format = detected.format
            actions.onSetFormat(detected.format)
        }
        return true
    }

    fun switchTo(f: Coordinates.Format) {
        if (f == format) return
        val current = position
        if (current != null) fill(f, current) else parts = Coordinates.Parts.empty(f)
        format = f
        actions.onSetFormat(f)
    }

    fun save() {
        val p = position ?: return
        val elevation = heightValue ?: Double.NaN
        if (editing != null) {
            actions.onUpdate(editing.id, name.ifBlank { null }, p.latitude, p.longitude, elevation, alsoSaved)
        } else {
            actions.onAdd(name.ifBlank { null }, p.latitude, p.longitude, elevation)
        }
        actions.onClose(true)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (editing != null) R.string.waypoint_edit else R.string.waypoint_add)) },
                navigationIcon = {
                    IconButton(onClick = { actions.onClose(false) }) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.home_cancel))
                    }
                },
                actions = {
                    Button(
                        onClick = { save() },
                        enabled = position != null && heightOk,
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
                // First choice: paste a copied position. A filled (tonal) button, so it reads as an
                // action and not as one more setting like the format row below it.
                if (clipHasText) {
                    FilledTonalButton(
                        onClick = {
                            scope.launch {
                                // The clipboard is read in the background, as Android asks.
                                val text = clipboard.getClipEntry()?.clipData
                                    ?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
                                pasteFailed = !applyPasted(text)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(AppIcons.Paste, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.waypoint_paste))
                    }
                }
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    val formats = Coordinates.Format.values()
                    formats.forEachIndexed { i, f ->
                        SegmentedButton(
                            selected = format == f,
                            onClick = { switchTo(f) },
                            shape = SegmentedButtonDefaults.itemShape(index = i, count = formats.size),
                        ) { Text(stringResource(FORMAT_LABELS.getValue(f))) }
                    }
                }
                if (pasteFailed) {
                    Text(stringResource(R.string.waypoint_paste_failed), style = MaterialTheme.typography.bodySmall, color = Warn)
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (coordinate in 0..1) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (format == Coordinates.Format.SWISS) {
                                Text(
                                    stringResource(if (coordinate == 0) R.string.waypoint_east else R.string.waypoint_north),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.width(48.dp),
                                )
                            } else {
                                val hemi = if (coordinate == 0) parts.latHemi else parts.lonHemi
                                OutlinedButton(
                                    onClick = {
                                        parts = if (coordinate == 0) {
                                            Coordinates.Parts(if (hemi == "N") "S" else "N", parts.lonHemi, parts.a, parts.b)
                                        } else {
                                            Coordinates.Parts(parts.latHemi, if (hemi == "E") "W" else "E", parts.a, parts.b)
                                        }
                                        edited = true
                                    },
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier.width(48.dp).height(56.dp),
                                ) { Text(hemi, style = MaterialTheme.typography.titleMedium) }
                            }
                            for (box in 0 until count) {
                                val last = box == count - 1
                                val decimals = last && format != Coordinates.Format.SWISS
                                val value = if (coordinate == 0) parts.a[box] else parts.b[box]
                                val index = coordinate * count + box
                                CoordinateBox(
                                    value = value,
                                    onValueChange = { typedText ->
                                        // A whole position pasted into one box (several characters at once):
                                        // filled in as with Paste coordinates, if it is one.
                                        if (typedText.length >= value.length + 6 && applyPasted(typedText)) {
                                            pasteFailed = false
                                            return@CoordinateBox
                                        }
                                        val allowed = typedText.filter {
                                            it.isDigit() || (decimals && (it == '.' || it == ',')) ||
                                                (format == Coordinates.Format.SWISS && (it == ' ' || it == '\''))
                                        }
                                        parts = parts.with(coordinate, box, allowed)
                                        edited = true
                                        pasteFailed = false
                                        if (!decimals && index + 1 < focus.size && allowed.length > value.length &&
                                            boxFull(format, coordinate, box, allowed)
                                        ) {
                                            focus[index + 1].requestFocus()
                                        }
                                    },
                                    suffix = when {
                                        format == Coordinates.Format.SWISS -> "m"
                                        box == 0 -> "°"
                                        box == 1 -> "′"
                                        else -> "″"
                                    },
                                    hint = coordinateHint(format, coordinate, box),
                                    keyboard = if (decimals) KeyboardType.Decimal else KeyboardType.Number,
                                    last = index + 1 >= focus.size,
                                    modifier = Modifier
                                        .weight(if (decimals || format == Coordinates.Format.SWISS) 1.6f else 1f)
                                        .focusRequester(focus[index]),
                                )
                            }
                        }
                    }
                    Text(
                        when {
                            position != null && outsideSwiss ->
                                formatPosition(position.latitude, position.longitude) + "\n" + stringResource(R.string.waypoint_outside_swiss)
                            position != null -> formatPosition(position.latitude, position.longitude)
                            anyTyped -> stringResource(R.string.waypoint_not_a_position)
                            else -> ""
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (position == null && anyTyped) Warn else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 54.dp),
                    )
                }

                NameInput(name) { name = it }
                OutlinedTextField(
                    state = heightState,
                    // The label stays in the frame, as in the mockup, also while the box is empty.
                    labelPosition = TextFieldLabelPosition.Cutout(isAlwaysMinimized = true),
                    label = { Text(stringResource(R.string.waypoint_height)) },
                    placeholder = { Text(units.heightUnit) },
                    suffix = { if (height.isNotEmpty()) Text(units.heightUnit) },
                    isError = !heightOk,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )

                // On a route, a waypoint goes into the course; it can also be a saved location.
                if (routeName != null) {
                    Row(Modifier.heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(stringResource(R.string.waypoint_also_saved), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                stringResource(R.string.waypoint_also_saved_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Switch(checked = alsoSaved, onCheckedChange = { alsoSaved = it })
                    }
                }

                if (editing != null) {
                    // At the bottom, away from the fields; on a short screen it scrolls with them.
                    Spacer(Modifier.weight(1f))
                    TextButton(
                        onClick = {
                            actions.onRemove(editing.id)
                            actions.onClose(false)
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier.offset(x = (-12).dp),
                    ) {
                        Icon(Icons.Outlined.Delete, contentDescription = null, tint = Warn, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.waypoint_remove), color = Warn)
                    }
                }
            }
        }
    }
}

/** Whether the clipboard holds text, from its description only, so it is not read. */
private fun ClipboardManager?.holdsText(): Boolean =
    this != null && hasPrimaryClip() && primaryClipDescription?.hasMimeType("text/*") == true
