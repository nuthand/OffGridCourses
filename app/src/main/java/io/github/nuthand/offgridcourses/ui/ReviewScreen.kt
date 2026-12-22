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

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import io.github.nuthand.offgridcourses.CoursePreview
import io.github.nuthand.offgridcourses.LoadedGpx
import io.github.nuthand.offgridcourses.MainViewModel
import io.github.nuthand.offgridcourses.Phase
import io.github.nuthand.offgridcourses.R
import io.github.nuthand.offgridcourses.UiState
import io.github.nuthand.offgridcourses.UploadState
import io.github.nuthand.offgridcourses.WaypointDraft
import io.github.nuthand.offgridcourses.course.CourseBuilder
import io.github.nuthand.offgridcourses.course.CoursePoints
import io.github.nuthand.offgridcourses.course.RouteShape
import io.github.nuthand.offgridcourses.gpx.RouteFiles
import io.github.nuthand.offgridcourses.ui.theme.Ok
import io.github.nuthand.offgridcourses.ui.theme.Route
import io.github.nuthand.offgridcourses.ui.theme.Warn
import java.nio.charset.StandardCharsets
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** What the review screen can do. */
class ReviewActions(
    val onBack: () -> Unit,
    val onChooseFile: () -> Unit,
    val onChooseWatch: () -> Unit,
    val onOpenInMapApp: () -> Unit,
    val onFocusItem: (Int) -> Unit,
    /** Selects a waypoint in the list, to show it on the map and profile. */
    val onSelectWaypoint: (Long) -> Unit,
    val onToggleItem: (Int) -> Unit,
    val onSetName: (String) -> Unit,
    val onSetPace: (String) -> Unit,
    /** Track or route index, and on or off. */
    val onSetTurns: (Int, Boolean) -> Unit,
    val onToggleWaypoint: (Long) -> Unit,
    val onCheckAllWaypoints: (Boolean) -> Unit,
    val onEditWaypoint: (Long) -> Unit,
    val onAddWaypoint: () -> Unit,
    val onSend: () -> Unit,
    val onCancel: () -> Unit,
    /** Dismisses the message that everything was sent. */
    val onSentDone: () -> Unit,
)

/**
 * Everything loaded, ready to send: a preview when there is a track or route, then one list of
 * tracks, routes and waypoints to tick, and a Send bar that stays at the bottom. A route's
 * details open in a sheet; a waypoint opens the editor.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(state: UiState, actions: ReviewActions) {
    val loaded = state.gpx
    val gpx = loaded?.gpx
    var menuOpen by remember { mutableStateOf(false) }
    var sheetFor by rememberSaveable { mutableStateOf<Int?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        loaded?.fileName?.let { displayName(it) } ?: stringResource(R.string.review_waypoints_title),
                        maxLines = 1,
                        overflow = TextOverflow.MiddleEllipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.more_options))
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.review_open_other_file)) },
                                onClick = {
                                    menuOpen = false
                                    actions.onChooseFile()
                                },
                            )
                            if (gpx != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.review_open_map_app)) },
                                    onClick = {
                                        menuOpen = false
                                        actions.onOpenInMapApp()
                                    },
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = { SendBar(state, actions) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.locationProblem) {
                Problem(stringResource(R.string.waypoint_link_error))
            }
            val projection = state.projection
            // Only with a track or route: waypoints alone, without a map underneath, show little.
            if (projection != null && state.previews.isNotEmpty()) {
                RoutePreview(
                    state.previews, loaded?.focused ?: 0, loaded?.checked.orEmpty(), state.waypoints,
                    state.selectedWaypointId, projection,
                ) { i -> actions.onFocusItem(i) }
                state.focusedPreview?.takeIf { it.shape.hasProfile() }?.let { p ->
                    // Only the selected waypoint, and only when it lies on this route.
                    val marker = state.selectedWaypointId?.let { id ->
                        val along = p.onRouteAlongM[id] ?: return@let null
                        val w = state.waypoints.firstOrNull { it.id == id } ?: return@let null
                        ProfileMarker(w.name, along, p.distanceM, w.elevation)
                    }
                    ElevationProfile(p.shape, marker)
                }
            }
            when {
                loaded == null -> Unit
                loaded.problem != null -> Problem(
                    stringResource(
                        when (loaded.problem) {
                            RouteFiles.Problem.ALPINEQUEST_LAYOUT -> R.string.gpx_error_aq_layout
                            RouteFiles.Problem.ALPINEQUEST_OTHER -> R.string.gpx_error_aq_other
                            RouteFiles.Problem.NOT_READABLE -> R.string.gpx_error
                            RouteFiles.Problem.TOO_LARGE -> R.string.gpx_error_too_large
                        },
                    ),
                )
                gpx == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.gpx_reading))
                }
                gpx.items.isEmpty() && gpx.waypoints.isEmpty() -> Problem(stringResource(R.string.gpx_no_items))
                else -> Unit
            }
            ItemList(state, actions) { i ->
                actions.onFocusItem(i)
                sheetFor = i
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    val index = sheetFor
    val preview = index?.let { i -> state.previews.firstOrNull { it.index == i } }
    if (loaded != null && preview != null) {
        ModalBottomSheet(
            onDismissRequest = { sheetFor = null },
            sheetState = rememberBottomSheetState(
                initialValue = SheetValue.Hidden,
                enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
            ),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            RouteSheet(state, loaded, preview, actions) { sheetFor = null }
        }
    }
}

@Composable
private fun Problem(text: String) {
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Text(text, color = Warn, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(16.dp))
    }
}

// ---- The list ----

/** "1 route · 2 waypoints", leaving out what there is none of. */
@Composable
internal fun contentsSummary(routes: Int, waypoints: Int): String {
    val parts = mutableListOf<String>()
    if (routes > 0) parts += pluralStringResource(R.plurals.n_routes, routes, routes)
    if (waypoints > 0) parts += pluralStringResource(R.plurals.n_waypoints, waypoints, waypoints)
    return parts.joinToString(" · ")
}

/** One list for everything: tracks and routes first, then waypoints, then Add waypoint. */
@Composable
private fun ItemList(state: UiState, actions: ReviewActions, onOpenRoute: (Int) -> Unit) {
    val loaded = state.gpx
    val items = loaded?.gpx?.items.orEmpty()
    val onRoute = state.previews.flatMap { it.onRouteIds }.toSet()
    val units = LocalUnits.current
    // With several routes, the one shown in colour on the map is marked here too.
    val several = items.size > 1
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 4.dp)) {
            var first = true
            items.forEachIndexed { index, item ->
                val preview = state.previews.firstOrNull { it.index == index }
                if (!first) RowDivider()
                first = false
                // While a waypoint is selected, that row carries the highlight.
                val selected = several && loaded?.focused == index && state.selectedWaypointId == null
                ListRow(
                    checked = loaded != null && index in loaded.checked,
                    onToggle = { actions.onToggleItem(index) },
                    icon = {
                        Icon(
                            AppIcons.Route,
                            contentDescription = null,
                            // The map's colours: the selected route orange, the others grey.
                            tint = if (!several || loaded?.focused == index) Route else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        )
                    },
                    selected = selected,
                    title = preview?.name ?: item.name ?: stringResource(R.string.gpx_unnamed),
                    subtitle = preview?.let { routeSummary(it, state.turnsOn(it)) },
                    onSelect = { actions.onFocusItem(index) },
                    onOpen = { onOpenRoute(index) },
                )
            }
            // Many waypoints are usually points of interest: then quick ticking for all of them.
            if (state.waypoints.size > MainViewModel.MAX_TICKED_WAYPOINTS) {
                if (!first) RowDivider()
                first = false
                WaypointBulkRow(
                    count = state.waypoints.size,
                    onAll = { actions.onCheckAllWaypoints(true) },
                    onNone = { actions.onCheckAllWaypoints(false) },
                )
            }
            state.waypoints.forEach { w ->
                if (!first) RowDivider()
                first = false
                ListRow(
                    checked = w.checked,
                    onToggle = { actions.onToggleWaypoint(w.id) },
                    icon = { Icon(AppIcons.Pin, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    title = w.name,
                    subtitle = if (w.elevation.isNaN()) null else units.height(w.elevation),
                    badge = if (w.id in onRoute) stringResource(R.string.waypoint_on_route) else null,
                    selected = state.selectedWaypointId == w.id,
                    onSelect = { actions.onSelectWaypoint(w.id) },
                    onOpen = { actions.onEditWaypoint(w.id) },
                )
            }
            if (!first) RowDivider()
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clickable(onClick = actions.onAddWaypoint)
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Text(
                    stringResource(R.string.waypoint_add),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun RowDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
}

/** "7.34 km · ↑ 850 m · 4:01 h · 17 turns", short enough for one line. */
@Composable
private fun routeSummary(p: CoursePreview, turnsOn: Boolean): String {
    val units = LocalUnits.current
    val parts = mutableListOf(units.distance(p.distanceM))
    if (p.hasElevation) parts += "↑\u00A0" + units.height(p.ascentM)
    parts += "${formatDuration(p.seconds)}\u00A0h"
    if (turnsOn && p.turnsFound > 0) parts += pluralStringResource(R.plurals.n_turns, p.turnsFound, p.turnsFound)
    return parts.joinToString(" · ")
}

/**
 * A row: tick box to send, then the item. Tapping the item selects it (map and profile follow);
 * the › strip on the right, behind a thin divider, opens its details.
 */
@Composable
private fun ListRow(
    checked: Boolean,
    onToggle: () -> Unit,
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String?,
    onSelect: () -> Unit,
    onOpen: () -> Unit,
    badge: String? = null,
    selected: Boolean = false,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .background(if (selected) Route.copy(alpha = 0.10f) else Color.Transparent)
            .heightIn(min = 64.dp)
            .padding(start = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Named after its item, for screen readers.
        Checkbox(checked = checked, onCheckedChange = { onToggle() }, modifier = Modifier.semantics { contentDescription = title })
        Row(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .clickable(onClick = onSelect)
                .padding(top = 10.dp, bottom = 10.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            icon()
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                if (subtitle != null || badge != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (subtitle != null) {
                            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (badge != null) Badge(badge)
                    }
                }
            }
        }
        VerticalDivider(
            color = MaterialTheme.colorScheme.outlineVariant,
            modifier = Modifier.padding(vertical = 14.dp),
        )
        Box(
            Modifier
                .width(56.dp)
                .fillMaxHeight()
                .clickable(onClickLabel = stringResource(R.string.review_details), onClick = onOpen),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = stringResource(R.string.review_details),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Badge(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onTertiaryContainer,
        modifier = Modifier
            .background(MaterialTheme.colorScheme.tertiaryContainer, RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

// ---- Route details ----

/** A route's details in a sheet: its name on the watch, figures, pacing, turns and its points. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RouteSheet(state: UiState, loaded: LoadedGpx, preview: CoursePreview, actions: ReviewActions, onDone: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.Route, contentDescription = null, tint = Route)
            Text(
                // What the app sends, whatever the file called it (track or route).
                stringResource(R.string.course_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 10.dp),
            )
        }
        NameField(loaded.loadId, loaded.focused, loaded.names[loaded.focused] ?: preview.name, actions.onSetName)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val units = LocalUnits.current
            Figure(units.distance(preview.distanceM))
            Figure(if (preview.hasElevation) "↑\u00A0" + units.height(preview.ascentM) else "↑\u00A0–")
            Figure(if (preview.hasElevation) "↓\u00A0" + units.height(preview.descentM) else "↓\u00A0–")
        }

        if (preview.heightsIncomplete) {
            Text(stringResource(R.string.heights_incomplete), style = MaterialTheme.typography.bodySmall, color = Warn)
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PacingField(state, actions.onSetPace, Modifier.weight(1f))
            Text(
                "${formatDuration(preview.seconds)}\u00A0h",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        // Drawn routes have it on unless switched off; tracks start off, as a recording's small
        // bends would give many needless turns. Turn it on for a planned line saved as a track.
        if (preview.drawn || preview.turnsFound > 0) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.Turn, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(stringResource(R.string.turns_title), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        pluralStringResource(R.plurals.n_turns, preview.turnsFound, preview.turnsFound),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = state.turnsOn(preview), onCheckedChange = { on -> actions.onSetTurns(preview.index, on) })
            }
        }

        val onRoute = state.waypoints.filter { it.id in preview.onRouteIds && it.checked }
        if (onRoute.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.on_this_route),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
                onRoute.forEach { Badge(CoursePoints.pointName(it.name)) }
            }
        }

        FilledTonalButton(onClick = onDone, modifier = Modifier.fillMaxWidth().height(48.dp)) {
            Text(stringResource(R.string.done))
        }
    }
}

@Composable
private fun Figure(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

/**
 * The course name as the watch will show it. Typing past the watch's limit is cut off, so what is
 * in the field is exactly what the watch gets; the count only shows near the limit. Clearing it
 * brings back the name from the file.
 */
@Composable
private fun NameField(loadId: Long, index: Int, initial: String, onSetName: (String) -> Unit) {
    // Kept here, not only in the view model, so the cursor does not jump while typing.
    var text by remember(loadId, index) { mutableStateOf(initial) }
    val bytes = text.toByteArray(StandardCharsets.UTF_8).size
    OutlinedTextField(
        value = text,
        onValueChange = { typed ->
            val cut = if (typed.toByteArray(StandardCharsets.UTF_8).size > CourseBuilder.MAX_NAME_BYTES) {
                CourseBuilder.shorten(typed, CourseBuilder.MAX_NAME_BYTES)
            } else {
                typed
            }
            text = cut
            onSetName(cut)
        },
        label = { Text(stringResource(R.string.waypoint_name)) },
        supportingText = if (bytes >= CourseBuilder.MAX_NAME_BYTES - 4) {
            { Text("$bytes / ${CourseBuilder.MAX_NAME_BYTES}") }
        } else {
            null
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** The pacing, as a drop-down field; each profile shows its figures under its name. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PacingField(state: UiState, onSetPace: (String) -> Unit, modifier: Modifier) {
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }, modifier = modifier) {
        OutlinedTextField(
            value = profileName(state.profile),
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.pace_label)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = open) },
            singleLine = true,
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            state.profiles.forEach { profile ->
                PaceItem(profileName(profile), profileSummary(profile)) {
                    open = false
                    onSetPace(profile.id)
                }
            }
        }
    }
}

@Composable
private fun PaceItem(name: String, note: String, onClick: () -> Unit) {
    DropdownMenuItem(
        text = {
            Column {
                Text(name)
                Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        onClick = onClick,
    )
}

// ---- Send bar ----

/**
 * Always at the bottom: Send with what will go, or the progress while sending, with the watch
 * underneath. Problems that stop sending are said here in one line. After sending, the full bar
 * stays until Done is tapped or something is changed.
 */
@Composable
private fun SendBar(state: UiState, actions: ReviewActions) {
    val routes = state.checkedCourses
    // Every ticked waypoint reaches the watch, also those that go inside a route.
    val waypoints = state.checkedWaypoints.size
    val upload = state.upload
    Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 3.dp) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // First of all, so it stays also when Bluetooth goes off or the app connects again.
            if (state.allSent && upload != null) {
                SentStatus(upload)
                Button(onClick = actions.onSentDone, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    Text(stringResource(R.string.sent_done))
                }
                return@Column
            }
            val connecting = state.phase == Phase.CONNECTING || state.phase == Phase.WAITING || state.phase == Phase.HANDSHAKE
            when {
                !state.hasPermission || !state.bluetoothOn -> Text(
                    stringResource(R.string.review_bluetooth_needed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Warn,
                )

                state.watch == null -> Button(onClick = actions.onChooseWatch, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    Text(stringResource(R.string.home_choose_watch))
                }

                upload != null && !upload.finished -> {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            upload.name,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            if (upload.count > 1) "${upload.position} / ${upload.count} · ${upload.percent}%" else "${upload.percent}%",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    LinearProgressIndicator(progress = { upload.percent / 100f }, modifier = Modifier.fillMaxWidth())
                    OutlinedButton(onClick = actions.onCancel, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Text(stringResource(R.string.stop))
                    }
                }

                connecting || state.sendWhenReady -> OutlinedButton(onClick = actions.onCancel, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        stringResource(if (state.phase == Phase.WAITING) R.string.state_waiting else R.string.state_connecting),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                else -> {
                    if (state.phase == Phase.FAILED) {
                        Text(failureText(state.phaseDetail), style = MaterialTheme.typography.bodySmall, color = Warn)
                    } else if (upload != null && upload.finished && !upload.success) {
                        Text(uploadFailureText(upload), style = MaterialTheme.typography.bodySmall, color = Warn)
                    }
                    Button(
                        // No watch chosen yet: choose one first (back here afterwards).
                        onClick = if (state.watch == null) actions.onChooseWatch else actions.onSend,
                        enabled = routes + waypoints > 0,
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(
                            if (routes + waypoints == 0) stringResource(R.string.review_nothing_ticked)
                            else stringResource(R.string.send_what, contentsSummary(routes, waypoints)),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** Everything arrived: the full bar, now green, with what was sent and where it is on the watch. */
@Composable
private fun SentStatus(upload: UploadState) {
    Column(
        // Read out by a screen reader when it appears.
        Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Filled.Check, contentDescription = null, tint = Ok, modifier = Modifier.size(20.dp))
            Text(
                stringResource(R.string.sent_message, upload.summary),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            Text("100%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LinearProgressIndicator(progress = { 1f }, modifier = Modifier.fillMaxWidth(), color = Ok)
        listOfNotNull(
            if (upload.withCourses) R.string.sent_where_courses else null,
            if (upload.withWaypoints) R.string.sent_where_waypoints else null,
        ).forEach {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    AppIcons.Watch,
                    contentDescription = stringResource(R.string.settings_watch),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// ---- Route preview ----

/**
 * Every track and route of the file on a plain background, north up: the selected one in full
 * colour with its start and finish, the others faded, unticked ones fainter still. Waypoints and a
 * scale bar too. The view fits the whole file, so it stays put when another item is selected.
 * No map tiles.
 */
@Composable
private fun RoutePreview(
    previews: List<CoursePreview>,
    focused: Int,
    checked: Set<Int>,
    waypoints: List<WaypointDraft>,
    selectedWaypointId: Long?,
    projection: RouteShape,
    onSelect: (Int) -> Unit,
) {
    val selected = previews.firstOrNull { it.index == focused } ?: previews.firstOrNull()
    val lineColor = Route
    val otherColor = MaterialTheme.colorScheme.onSurfaceVariant
    val startColor = Ok
    val finishColor = Warn
    val pointColor = MaterialTheme.colorScheme.primary
    val inkColor = MaterialTheme.colorScheme.onSurface
    val density = LocalDensity.current
    val units = LocalUnits.current
    // All shapes and waypoints share one projection, so their bounds can simply be combined.
    val wx = waypoints.map { projection.x(it.latitude, it.longitude) }
    val wy = waypoints.map { projection.y(it.latitude, it.longitude) }
    val minX = (previews.map { it.shape.minX } + wx).minOrNull() ?: 0f
    val maxX = (previews.map { it.shape.maxX } + wx).maxOrNull() ?: 0f
    val minY = (previews.map { it.shape.minY } + wy).minOrNull() ?: 0f
    val maxY = (previews.map { it.shape.maxY } + wy).maxOrNull() ?: 0f
    val description = selected?.let { stringResource(R.string.map_description, it.name) }.orEmpty()
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(230.dp)
            .semantics { contentDescription = description }
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
    ) {
        val wPx = with(density) { maxWidth.toPx() }
        val hPx = with(density) { maxHeight.toPx() }
        val pad = with(density) { 22.dp.toPx() }
        // More room at the top: a pin stands above its point.
        val padTop = with(density) { 40.dp.toPx() }
        // At least a few hundred metres across, so a single waypoint is not drawn at an absurd scale.
        val spanX = max(maxX - minX, MIN_SPAN_M)
        val spanY = max(maxY - minY, MIN_SPAN_M)
        val scale = min((wPx - 2 * pad) / spanX, (hPx - pad - padTop) / spanY) // pixels per metre
        val cx = (minX + maxX) / 2
        val cy = (minY + maxY) / 2
        val midY = padTop + (hPx - pad - padTop) / 2
        fun sx(x: Float) = wPx / 2 + (x - cx) * scale
        fun sy(y: Float) = midY - (y - cy) * scale

        val barMetres = units.scaleLength(wPx / 4 / scale)
        val barPx = (barMetres * scale).toFloat()

        val reach = with(density) { 24.dp.toPx() }
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(previews, scale, cx, cy) {
                    // Tapping near a line selects that track or route, as in the list below.
                    detectTapGestures { tap ->
                        var best = -1
                        var bestDistance = reach
                        previews.forEach { p ->
                            val xs = p.shape.xs
                            val ys = p.shape.ys
                            for (i in xs.indices) {
                                val a = Offset(sx(xs[i]), sy(ys[i]))
                                val b = if (i + 1 < xs.size) Offset(sx(xs[i + 1]), sy(ys[i + 1])) else a
                                val d = distanceToSegment(tap, a, b)
                                if (d < bestDistance) {
                                    bestDistance = d
                                    best = p.index
                                }
                            }
                        }
                        if (best >= 0) onSelect(best)
                    }
                },
        ) {
            fun line(shape: RouteShape): Path? {
                if (shape.xs.size < 2) return null
                return Path().apply {
                    moveTo(sx(shape.xs[0]), sy(shape.ys[0]))
                    for (i in 1 until shape.xs.size) lineTo(sx(shape.xs[i]), sy(shape.ys[i]))
                }
            }
            // The others first, so the selected one is drawn on top.
            previews.filter { it !== selected }.forEach { p ->
                val alpha = if (p.index in checked) 0.45f else 0.2f
                line(p.shape)?.let {
                    drawPath(it, otherColor.copy(alpha = alpha), style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
            val shape = selected?.shape
            if (shape != null) {
                line(shape)?.let {
                    drawPath(it, lineColor, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
            // Waypoints: ticked ones as solid dots with a white ring, unticked ones faint.
            waypoints.forEachIndexed { i, w ->
                val c = Offset(sx(wx[i]), sy(wy[i]))
                if (w.checked) {
                    drawCircle(Color.White, radius = 6.dp.toPx(), center = c)
                    drawCircle(pointColor, radius = 4.5.dp.toPx(), center = c)
                } else {
                    drawCircle(pointColor.copy(alpha = 0.3f), radius = 4.dp.toPx(), center = c)
                }
                // The waypoint selected in the list: a ring around its dot.
                if (w.id == selectedWaypointId) {
                    drawCircle(pointColor, radius = 10.dp.toPx(), center = c, style = Stroke(width = 2.dp.toPx()))
                }
            }
            val n = shape?.xs?.size ?: 0
            if (shape != null && n >= 1) {
                // Finish first, so on a round trip the start pin stays on top.
                drawPin(Offset(sx(shape.xs[n - 1]), sy(shape.ys[n - 1])), finishColor, PinIcon.STOP)
                drawPin(Offset(sx(shape.xs[0]), sy(shape.ys[0])), startColor, PinIcon.PLAY)
            }
            // Scale bar, bottom left.
            val bx = 14.dp.toPx()
            val by = size.height - 12.dp.toPx()
            drawLine(inkColor, Offset(bx, by), Offset(bx + barPx, by), strokeWidth = 2.dp.toPx())
            drawLine(inkColor, Offset(bx, by - 4.dp.toPx()), Offset(bx, by), strokeWidth = 2.dp.toPx())
            drawLine(inkColor, Offset(bx + barPx, by - 4.dp.toPx()), Offset(bx + barPx, by), strokeWidth = 2.dp.toPx())
            // North arrow, top right.
            val ax = size.width - 18.dp.toPx()
            val ay = 34.dp.toPx()
            val arrow = Path().apply {
                moveTo(ax, ay - 12.dp.toPx())
                lineTo(ax + 6.dp.toPx(), ay + 4.dp.toPx())
                lineTo(ax, ay)
                lineTo(ax - 6.dp.toPx(), ay + 4.dp.toPx())
                close()
            }
            drawPath(arrow, inkColor)
        }
        Text(
            units.scaleLabel(barMetres),
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 14.dp, bottom = 16.dp),
        )
        Text(
            "N",
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 2.dp, end = 13.dp),
        )
    }
}

private const val MIN_SPAN_M = 300f

/** Distance in pixels from a point to the line piece between a and b. */
private fun distanceToSegment(p: Offset, a: Offset, b: Offset): Float {
    val dx = b.x - a.x
    val dy = b.y - a.y
    val lengthSquared = dx * dx + dy * dy
    val t = if (lengthSquared == 0f) 0f else (((p.x - a.x) * dx + (p.y - a.y) * dy) / lengthSquared).coerceIn(0f, 1f)
    val x = a.x + t * dx - p.x
    val y = a.y + t * dy - p.y
    return sqrt(x * x + y * y)
}

private enum class PinIcon { PLAY, STOP }

/**
 * A classic map pin whose tip is on [tip]: a round head with a pointed foot, a white edge so it
 * stands out on the line, and a white play or stop symbol in the head.
 */
private fun DrawScope.drawPin(tip: Offset, color: Color, icon: PinIcon) {
    val r = 9.dp.toPx()
    val edge = 1.5.dp.toPx()
    val head = Offset(tip.x, tip.y - 2.3f * r)

    // Head and foot drawn separately: one path holding both could leave a hole where they overlap.
    fun pin(radius: Float, foot: Offset, fill: Color) {
        val d = foot.y - head.y
        // Where the lines from the foot touch the round head.
        val cos = radius / d
        val sin = sqrt(1 - cos * cos)
        drawPath(
            Path().apply {
                moveTo(foot.x, foot.y)
                lineTo(head.x - radius * sin, head.y + radius * cos)
                lineTo(head.x + radius * sin, head.y + radius * cos)
                close()
            },
            fill,
        )
        drawCircle(fill, radius = radius, center = head)
    }
    pin(r + edge, Offset(tip.x, tip.y + edge), Color.White)
    pin(r, tip, color)

    val s = r * 0.42f
    when (icon) {
        PinIcon.PLAY -> drawPath(
            Path().apply {
                moveTo(head.x - s * 0.7f, head.y - s)
                lineTo(head.x + s, head.y)
                lineTo(head.x - s * 0.7f, head.y + s)
                close()
            },
            Color.White,
        )
        PinIcon.STOP -> drawRect(
            Color.White,
            topLeft = Offset(head.x - s * 0.8f, head.y - s * 0.8f),
            size = Size(s * 1.6f, s * 1.6f),
        )
    }
}

/** The selected waypoint on the profile: where along the route it lies, and its own height if known. */
private class ProfileMarker(val name: String, val alongM: Double, val routeM: Double, val elevationM: Double)

/**
 * Height against distance, with the lowest and highest point labelled; [marker], when given, as a
 * dot on the line with its name and, below it, its distance and height.
 */
@Composable
private fun ElevationProfile(shape: RouteShape, marker: ProfileMarker? = null) {
    val units = LocalUnits.current
    val fill = Route.copy(alpha = 0.18f)
    val line = Route
    val pointColor = MaterialTheme.colorScheme.primary
    val dotEdge = MaterialTheme.colorScheme.surface
    val measurer = rememberTextMeasurer()
    val nameStyle = MaterialTheme.typography.labelMedium.copy(color = pointColor, fontWeight = FontWeight.Medium)
    val detailStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val description = stringResource(R.string.profile_description)
    Box(
        Modifier
            .fillMaxWidth()
            .height(110.dp)
            .semantics { contentDescription = description }
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
    ) {
        Canvas(
            Modifier
                .fillMaxSize()
                .padding(start = 12.dp, end = 12.dp, top = 22.dp, bottom = 22.dp),
        ) {
            val d = shape.profileDistM
            val e = shape.profileElevM
            val total = max(d[d.size - 1], 1f)
            val range = max(shape.maxElevM - shape.minElevM, 10f)
            fun px(i: Int) = d[i] / total * size.width
            fun py(i: Int) = size.height - (e[i] - shape.minElevM) / range * size.height
            val top = Path().apply {
                moveTo(px(0), py(0))
                for (i in 1 until d.size) lineTo(px(i), py(i))
            }
            val area = Path().apply {
                addPath(top)
                lineTo(px(d.size - 1), size.height)
                lineTo(px(0), size.height)
                close()
            }
            drawPath(area, fill)
            drawPath(top, line, style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round))
            if (marker != null && marker.routeM > 0) {
                // The profile's own distances may differ a little from the course's: go by fraction.
                val at = (marker.alongM / marker.routeM).toFloat().coerceIn(0f, 1f) * total
                var j = 1
                while (j < d.size - 1 && d[j] < at) j++
                val span = d[j] - d[j - 1]
                val t = if (span > 0) ((at - d[j - 1]) / span).coerceIn(0f, 1f) else 0f
                val lineElev = e[j - 1] + (e[j] - e[j - 1]) * t
                val dot = Offset(at / total * size.width, size.height - (lineElev - shape.minElevM) / range * size.height)
                drawCircle(dotEdge, radius = 6.dp.toPx(), center = dot)
                drawCircle(pointColor, radius = 4.5.dp.toPx(), center = dot)
                // Name, and below it distance and height: beside the dot, on the side with more room.
                val height = if (marker.elevationM.isNaN()) lineElev.toDouble() else marker.elevationM
                val detail = units.distance(marker.alongM) + " · " + units.height(height)
                val gap = 9.dp.toPx()
                val onLeft = dot.x > size.width / 2
                val room = (if (onLeft) dot.x else size.width - dot.x) - gap
                if (room > 24.dp.toPx()) {
                    val limit = Constraints(maxWidth = room.toInt())
                    val nameText = measurer.measure(marker.name, nameStyle, maxLines = 1, overflow = TextOverflow.Ellipsis, constraints = limit)
                    val detailText = measurer.measure(detail, detailStyle, maxLines = 1, overflow = TextOverflow.Ellipsis, constraints = limit)
                    val blockH = nameText.size.height + detailText.size.height
                    val y0 = (dot.y - blockH / 2f).coerceIn(-14.dp.toPx(), size.height + 14.dp.toPx() - blockH)
                    fun x(w: Int) = if (onLeft) dot.x - gap - w else dot.x + gap
                    // A soft panel behind the label, so the profile line never runs through the text.
                    val widest = maxOf(nameText.size.width, detailText.size.width)
                    val pad = 4.dp.toPx()
                    drawRoundRect(
                        color = dotEdge.copy(alpha = 0.6f),
                        topLeft = Offset(x(widest) - pad, y0 - pad / 2),
                        size = Size(widest + 2 * pad, blockH + pad),
                        cornerRadius = CornerRadius(6.dp.toPx()),
                    )
                    drawText(nameText, topLeft = Offset(x(nameText.size.width), y0))
                    drawText(detailText, topLeft = Offset(x(detailText.size.width), y0 + nameText.size.height))
                }
            }
        }
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        Text(
            units.height(shape.maxElevM.toDouble()),
            style = MaterialTheme.typography.labelSmall,
            color = muted,
            modifier = Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 4.dp),
        )
        Text(
            units.height(shape.minElevM.toDouble()),
            style = MaterialTheme.typography.labelSmall,
            color = muted,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 4.dp),
        )
        Text(
            units.distance(shape.profileDistM[shape.profileDistM.size - 1].toDouble()),
            style = MaterialTheme.typography.labelSmall,
            color = muted,
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 4.dp),
        )
    }
}

/**
 * "30 waypoints" with All and None. The count always stays on one line; when the buttons do not
 * fit beside it (a narrow screen, a long translation), they move to a line of their own.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WaypointBulkRow(count: Int, onAll: () -> Unit, onNone: () -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            pluralStringResource(R.plurals.n_waypoints, count, count),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.align(Alignment.CenterVertically).padding(end = 8.dp),
        )
        Row(Modifier.align(Alignment.CenterVertically)) {
            TextButton(onClick = onAll) { Text(stringResource(R.string.waypoint_select_all), maxLines = 1) }
            TextButton(onClick = onNone) { Text(stringResource(R.string.waypoint_select_none), maxLines = 1) }
        }
    }
}
