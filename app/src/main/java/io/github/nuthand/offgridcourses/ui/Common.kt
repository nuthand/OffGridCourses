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
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nuthand.offgridcourses.Phase
import io.github.nuthand.offgridcourses.R
import io.github.nuthand.offgridcourses.LoadedGpx
import io.github.nuthand.offgridcourses.UiState
import io.github.nuthand.offgridcourses.UploadState
import io.github.nuthand.offgridcourses.ble.WatchConnection
import io.github.nuthand.offgridcourses.course.Pace
import io.github.nuthand.offgridcourses.gpx.GpxFile
import io.github.nuthand.offgridcourses.protocol.MultiLinkV2
import java.util.Locale
import kotlin.math.roundToInt
import io.github.nuthand.offgridcourses.WatchReport
import io.github.nuthand.offgridcourses.ui.theme.Ok
import io.github.nuthand.offgridcourses.ui.theme.Warn


/** A bordered card, for the notices on Home. */
@Composable
internal fun Section(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@Composable
internal fun NoticeCard(title: String, body: String, button: String, onClick: () -> Unit) {
    Section {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = onClick, modifier = Modifier.padding(top = 4.dp)) { Text(button) }
    }
}

/**
 * What the watch told about itself, for the Watch details sheet: plain rows, labels in a fixed
 * column, and the longer lists folded away.
 */
@Composable
internal fun WatchDetails(report: WatchReport) {
    var showCapabilities by remember { mutableStateOf(false) }
    var showFileTypes by remember { mutableStateOf(false) }
    Text(stringResource(R.string.settings_watch_details), style = MaterialTheme.typography.titleLarge)
    report.info?.let { info ->
        InfoRow(stringResource(R.string.report_model), report.modelName ?: info.deviceName)
        InfoRow(stringResource(R.string.report_software), info.softwareVersion)
        InfoRow(stringResource(R.string.report_product), info.productNumber.toString())
        InfoRow(stringResource(R.string.report_max_packet), info.maxPacketSize.toString())
    }
    report.link?.let { InfoRow(stringResource(R.string.report_link), shortLink(it)) }
    report.mtu?.let { InfoRow(stringResource(R.string.report_mtu), it.toString()) }
    report.fileTypes?.let { types ->
        ExpandRow(stringResource(R.string.report_file_types, types.size), showFileTypes) { showFileTypes = !showFileTypes }
        if (showFileTypes) MonoList(types.map { it.toString() })
    }
    if (report.capabilities.isNotEmpty()) {
        ExpandRow(stringResource(R.string.report_capabilities, report.capabilities.size), showCapabilities) {
            showCapabilities = !showCapabilities
        }
        if (showCapabilities) MonoList(report.capabilities.map { it.name })
    }
}

/** "Multi-link (v2)" or "Direct (v1)"; the handle and the reliable layer are in the log. */
private fun shortLink(description: String): String = when {
    description.startsWith("protocol v2") -> "Multi-link (v2)"
    description.startsWith("protocol v1") -> "Direct (v1)"
    else -> description
}

/** Text for a failure code from the connection, or the watch's own refusal reason. */
@Composable
internal fun failureText(code: String?): String = when (code) {
    MultiLinkV2.REFUSED_IN_USE -> stringResource(R.string.fail_in_use)
    WatchConnection.FAIL_NO_ANSWER -> stringResource(R.string.fail_no_answer)
    WatchConnection.FAIL_SERVICES -> stringResource(R.string.fail_services)
    WatchConnection.FAIL_LOST -> stringResource(R.string.fail_lost)
    WatchConnection.FAIL_NOT_GARMIN -> stringResource(R.string.fail_not_garmin)
    WatchConnection.FAIL_NOT_READY -> stringResource(R.string.fail_not_ready)
    WatchConnection.FAIL_BUSY -> stringResource(R.string.fail_busy)
    WatchConnection.FAIL_STOPPED -> stringResource(R.string.fail_stopped)
    WatchConnection.FAIL_CONVERT -> stringResource(R.string.fail_convert)
    else -> stringResource(R.string.fail_rejected, code ?: "?")
}

internal fun formatDuration(seconds: Long): String {
    val minutes = (seconds + 30) / 60
    return String.format(Locale.ROOT, "%d:%02d", minutes / 60, minutes % 60)
}

/** Why a send stopped, in one line: the connection's reason or the watch's refusal. */
@Composable
internal fun uploadFailureText(upload: UploadState): String {
    val reason = when (upload.error) {
        null, WatchConnection.FAIL_NO_ANSWER, WatchConnection.FAIL_LOST, WatchConnection.FAIL_NOT_READY, WatchConnection.FAIL_BUSY,
        WatchConnection.FAIL_STOPPED, WatchConnection.FAIL_CONVERT ->
            failureText(upload.error)
        else -> if (upload.error.contains("UNSUPPORTED")) stringResource(R.string.fail_unsupported)
            else stringResource(R.string.upload_refused, upload.error)
    }
    return if (upload.count > 1) stringResource(R.string.upload_failed_batch, upload.name, upload.position, upload.count, reason)
    else stringResource(R.string.upload_failed, reason)
}

@Composable
internal fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.42f))
        Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(0.58f))
    }
}

@Composable
internal fun ExpandRow(label: String, expanded: Boolean, onToggle: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = onToggle) {
            Text(stringResource(if (expanded) R.string.report_hide else R.string.report_show))
        }
    }
}

@Composable
internal fun MonoList(lines: List<String>) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp))
            .padding(10.dp),
    ) {
        lines.forEach { Text(it, fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 17.sp) }
    }
}
