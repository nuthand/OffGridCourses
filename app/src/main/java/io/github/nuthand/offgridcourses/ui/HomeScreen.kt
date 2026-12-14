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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nuthand.offgridcourses.Phase
import io.github.nuthand.offgridcourses.R
import io.github.nuthand.offgridcourses.UiState
import io.github.nuthand.offgridcourses.ui.theme.Ok
import io.github.nuthand.offgridcourses.ui.theme.Route
import io.github.nuthand.offgridcourses.ui.theme.Warn

/**
 * The start screen: the watch as a chip, and the two ways to start, a file or a waypoint typed in.
 * What is loaded can be picked up again. Nothing to read; only what is needed to act.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: UiState,
    onRequestPermission: () -> Unit,
    onEnableBluetooth: () -> Unit,
    onChooseWatch: () -> Unit,
    onChooseFile: () -> Unit,
    onOpenReview: () -> Unit,
    onOpenSettings: () -> Unit,
    onAddWaypoint: () -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.settings_title))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when {
                !state.hasPermission -> NoticeCard(
                    title = stringResource(R.string.home_permission_title),
                    body = stringResource(R.string.home_permission_body),
                    button = stringResource(R.string.home_permission_button),
                    onClick = onRequestPermission,
                )

                !state.bluetoothOn -> NoticeCard(
                    title = stringResource(R.string.home_bluetooth_off_title),
                    body = stringResource(R.string.home_bluetooth_off_body),
                    button = stringResource(R.string.home_bluetooth_off_button),
                    onClick = onEnableBluetooth,
                )

                else -> WatchChip(state, onChooseWatch)
            }
            Spacer(Modifier.height(12.dp))

            // Equal heights: both tiles grow with the taller one when a subtitle wraps.
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StartTile(
                    icon = AppIcons.OpenFile,
                    title = stringResource(R.string.home_open_file),
                    subtitle = stringResource(R.string.home_open_file_sub),
                    container = MaterialTheme.colorScheme.primary,
                    content = MaterialTheme.colorScheme.onPrimary,
                    onClick = onChooseFile,
                    modifier = Modifier.weight(1f),
                )
                StartTile(
                    icon = AppIcons.AddPin,
                    title = stringResource(R.string.waypoint_add),
                    subtitle = stringResource(R.string.home_add_waypoint_sub),
                    container = MaterialTheme.colorScheme.primaryContainer,
                    content = MaterialTheme.colorScheme.onPrimaryContainer,
                    onClick = onAddWaypoint,
                    modifier = Modifier.weight(1f),
                )
            }

            if (state.gpx != null || state.waypoints.isNotEmpty()) {
                ContinueCard(state, onOpenReview)
            }
        }
    }
}

/** The chosen watch and whether it is connected; tap to choose another. */
@Composable
internal fun WatchChip(state: UiState, onClick: () -> Unit) {
    val watch = state.watch
    val dot: Color = when (state.phase) {
        Phase.READY -> Ok
        Phase.CONNECTING, Phase.WAITING, Phase.HANDSHAKE -> MaterialTheme.colorScheme.tertiary
        Phase.FAILED -> Warn
        else -> MaterialTheme.colorScheme.outline
    }
    AssistChip(
        onClick = onClick,
        label = { Text(watch?.name ?: stringResource(R.string.home_choose_watch)) },
        leadingIcon = { Icon(AppIcons.Watch, contentDescription = null, modifier = Modifier.size(18.dp)) },
        trailingIcon = if (watch != null) {
            { Box(Modifier.size(8.dp).background(dot, CircleShape)) }
        } else {
            null
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StartTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    container: Color,
    content: Color,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(28.dp),
        color = container,
        contentColor = content,
        // A minimum, not a fixed height: a subtitle on two lines, larger system text or a longer
        // translation makes the tile taller instead of cutting the text off.
        modifier = modifier.fillMaxHeight().heightIn(min = 168.dp),
    ) {
        Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(36.dp))
            // Some room under the icon also when the text fills the tile.
            Column(Modifier.padding(top = 16.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

/** What is loaded: the file's name, or the collected waypoints, with what is in it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ContinueCard(state: UiState, onClick: () -> Unit) {
    val title = state.gpx?.fileName?.let { displayName(it) } ?: stringResource(R.string.review_waypoints_title)
    val routes = state.gpx?.gpx?.items?.size ?: 0
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (routes > 0) AppIcons.Route else AppIcons.Pin,
                contentDescription = null,
                tint = if (routes > 0) Route else MaterialTheme.colorScheme.primary,
            )
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(
                    stringResource(R.string.home_continue),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    contentsSummary(routes, state.waypoints.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A file name without its extension, as a title. */
internal fun displayName(fileName: String): String {
    val dot = fileName.lastIndexOf('.')
    return if (dot > 0) fileName.substring(0, dot) else fileName
}
