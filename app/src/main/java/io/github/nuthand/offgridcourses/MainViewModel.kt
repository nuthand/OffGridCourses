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
package io.github.nuthand.offgridcourses

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.nuthand.offgridcourses.ble.WatchConnection
import io.github.nuthand.offgridcourses.course.Coordinates
import io.github.nuthand.offgridcourses.course.CourseBuilder
import io.github.nuthand.offgridcourses.course.CoursePoints
import io.github.nuthand.offgridcourses.course.PacingProfile
import io.github.nuthand.offgridcourses.course.RouteShape
import io.github.nuthand.offgridcourses.gpx.GpxFile
import io.github.nuthand.offgridcourses.gpx.GeoUri
import io.github.nuthand.offgridcourses.gpx.RouteFiles
import io.github.nuthand.offgridcourses.fit.LocationFile
import io.github.nuthand.offgridcourses.log.TransferLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import io.github.nuthand.offgridcourses.protocol.GarminCapability
import io.github.nuthand.offgridcourses.protocol.WatchSession
import io.github.nuthand.offgridcourses.ui.UnitChoice
import io.github.nuthand.offgridcourses.ui.systemLocale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** A device bonded to this phone that could be the watch. */
data class BondedWatch(val address: String, val name: String, val looksGarmin: Boolean)

enum class Phase { IDLE, CONNECTING, WAITING, HANDSHAKE, READY, DISCONNECTED, FAILED }

/** What the watch reported during the handshake. */
data class WatchReport(
    val link: String? = null,
    val mtu: Int? = null,
    val info: WatchSession.DeviceInfo? = null,
    val capabilities: List<GarminCapability> = emptyList(),
    val fileTypes: List<WatchSession.FileTypeEntry>? = null,
) {
    /** The watch sends its name in two parts, for example "Forerunner" and "945". */
    val modelName: String?
        get() = info?.let { i ->
            val name = i.deviceName.trim()
            val model = i.deviceModel.trim()
            when {
                model.isEmpty() -> name
                name.isEmpty() || model.contains(name, ignoreCase = true) -> model
                else -> "$name $model"
            }
        }
}

/** A file being sent, or the outcome of the last one. */
data class UploadState(
    val name: String,
    val sentBytes: Int = 0,
    val totalBytes: Int = 0,
    val finished: Boolean = false,
    val success: Boolean = false,
    val error: String? = null,
    /** Position in a batch, 1-based, and the batch size. */
    val position: Int = 1,
    val count: Int = 1,
    /** What the whole batch sent, for the message when it is done ("2 courses and 3 waypoints"). */
    val summary: String = name,
    /** The batch included waypoints, so the message can say where to find them on the watch. */
    val withWaypoints: Boolean = false,
    val withCourses: Boolean = true,
    /** Different for every press of Send. */
    val batchId: Long = 0,
) {
    val percent: Int get() = if (totalBytes > 0) (100L * sentBytes / totalBytes).toInt() else 0
}

/** A route file the user picked or shared (GPX, KML, KMZ or AlpineQuest), with what to send and under which names. */
data class LoadedGpx(
    val fileName: String,
    /** Different for every load, also of the same file, so screens can reset what was typed. */
    val loadId: Long = 0,
    val gpx: GpxFile? = null,
    /** Why the file could not be read; null while reading and when it was read. */
    val problem: RouteFiles.Problem? = null,
    val format: RouteFiles.Format? = null,
    /** Default course names by item: their own name, else the file name, numbered if several. */
    val defaultNames: List<String> = emptyList(),
    /** Tracks and routes ticked for sending. */
    val checked: Set<Int> = emptySet(),
    /** The track or route shown in the preview and whose name can be edited. */
    val focused: Int = 0,
    /** Names typed by the user, by item; others use the default course name. */
    val names: Map<Int, String> = emptyMap(),
    /** Tracks (not drawn) whose turn instructions are switched on; off unless chosen. */
    val trackTurns: Set<Int> = emptySet(),
) {
    val focusedItem: GpxFile.Item? get() = gpx?.items?.getOrNull(focused)
}

/** One track or route converted with the current pace, for the figures on screen. */
data class CoursePreview(
    val index: Int,
    val name: String,
    val distanceM: Double,
    val ascentM: Double,
    val descentM: Double,
    val hasElevation: Boolean,
    /** Heights are missing on too long a part, so climb is not counted. */
    val heightsIncomplete: Boolean = false,
    val seconds: Long,
    val points: Int,
    val shape: RouteShape,
    /** Drawn by hand, so turn instructions are on unless switched off; other tracks start off. */
    val drawn: Boolean = false,
    val turnsFound: Int = 0,
    /** Waypoints (ticked or not) that lie on this track or route. */
    val onRouteIds: List<Long> = emptyList(),
    /** How far along this track or route each of [onRouteIds] lies, in metres. */
    val onRouteAlongM: Map<Long, Double> = emptyMap(),
)

/** A waypoint to send: from the loaded file, typed in, or opened from another app as a location. */
data class WaypointDraft(
    val id: Long,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    /** Metres, or NaN. */
    val elevation: Double,
    val checked: Boolean,
    /** From the loaded file; the others stay until they are sent or removed. */
    val fromFile: Boolean,
    /** On a route it goes into the course; this also sends it as a saved location. */
    val alsoSaved: Boolean = false,
    /** Already on the watch; only for waypoints that are not from a file. */
    val sent: Sent = Sent.NO,
)

/** The screens of the app. */
enum class Screen { HOME, PICKER, REVIEW, SETTINGS, EDITOR, PROFILES, PROFILE_EDIT }

data class UiState(
    val hasPermission: Boolean = false,
    val bluetoothOn: Boolean = false,
    val watch: BondedWatch? = null,
    val phase: Phase = Phase.IDLE,
    val phaseDetail: String? = null,
    val report: WatchReport? = null,
    val upload: UploadState? = null,
    val gpx: LoadedGpx? = null,
    /** The pacing profiles, in the user's order, and the one routes are timed with. */
    val profiles: List<PacingProfile> = PacingProfile.standard(0),
    val paceId: String = PacingProfile.FLAT,
    /** The profile the profile editor shows; null for a new one. */
    val editingProfileId: String? = null,
    /** Bluetooth messages in the log as well, for finding problems. */
    val debugLog: Boolean = false,
    /** Every track and route of the loaded file, converted with the current pace and names. */
    val previews: List<CoursePreview> = emptyList(),
    /** Waypoints from the file and the ones collected by hand or from other apps. */
    val waypoints: List<WaypointDraft> = emptyList(),
    /** The projection the preview draws with, shared by all tracks, routes and waypoints. */
    val projection: RouteShape? = null,
    /** Turn instructions on drawn routes; other tracks are switched one by one in [LoadedGpx.trackTurns]. */
    val turnInstructions: Boolean = true,
    /** The waypoint the editor shows; null for a new one. */
    val editingId: Long? = null,
    /**
     * The waypoint selected in the list, shown with a ring on the map and, when it lies on the
     * selected route, on its elevation profile. Null when a track or route is selected instead.
     */
    val selectedWaypointId: Long? = null,
    val coordinateFormat: Coordinates.Format = Coordinates.Format.DECIMAL,
    /** Metric or imperial on screen. */
    val units: UnitChoice = UnitChoice.METRIC,
    /** A location from another app could not be read. */
    val locationProblem: Boolean = false,
    /** Send was pressed while not connected: send as soon as the handshake is done. */
    val sendWhenReady: Boolean = false,
    /** Something was changed since Send was pressed, so there may be more to send afterwards. */
    val changedWhileSending: Boolean = false,
) {
    /** The profile routes are timed with. */
    val profile: PacingProfile get() = profiles.firstOrNull { it.id == paceId } ?: profiles.first()
    val focusedPreview: CoursePreview? get() = gpx?.let { g -> previews.firstOrNull { it.index == g.focused } }
    val sending: Boolean get() = upload?.finished == false || sendWhenReady
    /** Everything arrived; stays so until Done is tapped or something is changed. */
    val allSent: Boolean get() = !sending && upload?.success == true
    val checkedWaypoints: List<WaypointDraft> get() = waypoints.filter { it.checked }

    /** Whether this track or route goes with turn instructions. */
    fun turnsOn(p: CoursePreview): Boolean =
        if (p.drawn) turnInstructions else gpx?.trackTurns?.contains(p.index) == true
    val checkedCourses: Int get() = gpx?.checked?.count { i -> previews.any { it.index == i } } ?: 0
    /** Waypoints that go into a course being sent, as named points. */
    val onCheckedRoutes: Set<Long> get() = previews.filter { gpx?.checked?.contains(it.index) == true }.flatMap { it.onRouteIds }.toSet()
    /** Ticked waypoints that are sent as saved locations: the ones on a route only if asked. */
    val waypointsToSend: List<WaypointDraft> get() {
        val onRoute = onCheckedRoutes
        return checkedWaypoints.filter { it.id !in onRoute || it.alsoSaved }
    }
    /** The review screen has something to show. */
    val hasContent: Boolean get() = gpx != null || waypoints.isNotEmpty() || locationProblem
}

@SuppressLint("MissingPermission") // Every Bluetooth call is guarded by hasPermission().
class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = application.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val bluetoothManager = application.getSystemService(BluetoothManager::class.java)

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()


    private val _screen = MutableStateFlow(Screen.HOME)
    val screen: StateFlow<Screen> = _screen.asStateFlow()

    /** Screens to go back to. Survives rotation with the view model. */
    private val backStack = ArrayDeque<Screen>()

    fun show(screen: Screen) {
        if (_screen.value == screen) return
        if (screen == Screen.HOME) backStack.clear() else backStack.addLast(_screen.value)
        goTo(screen)
        if (screen == Screen.REVIEW) connectIfIdle()
    }

    /** Back in the app: check Bluetooth and the watch, and connect again if a file is open. */
    fun onForeground() {
        refresh()
        if (_screen.value == Screen.REVIEW) connectIfIdle()
    }

    /**
     * Connects in the background while a file is open, so the watch is ready when Send is
     * pressed. Not after a failure: that stays on screen until the user tries again.
     */
    private fun connectIfIdle() {
        val s = _state.value
        if (connection != null || s.watch == null || !hasPermission()) return
        if (bluetoothManager?.adapter?.isEnabled != true) return
        if (s.phase != Phase.IDLE && s.phase != Phase.DISCONNECTED) return
        connect()
    }

    /** Back from a screen; false when on the home screen, so the app closes. */
    fun back(): Boolean {
        if (_screen.value == Screen.HOME) return false
        goTo(backStack.removeLastOrNull() ?: Screen.HOME)
        return true
    }

    private fun goTo(screen: Screen) {
        _screen.value = screen
        if (screen == Screen.HOME) {
            _state.update { it.leftForHome() }
            updatePreviews()
        }
    }

    private var connection: WatchConnection? = null

    /** Identifies the current connection, so late callbacks from an old one are ignored. */
    @Volatile
    private var connectionToken: Any? = null

    /** What is being sent, or waits for the connection. Only touched on the main thread. */
    private var batch: SendBatch? = null
    private var nextBatchId = 1L
    private var dismissedAt = System.nanoTime() - DOUBLE_TAP_NS
    private var nextWaypointId = 1L

    init {
        val units = unitsAtStart()
        val kept = WaypointStore.decode(prefs.getString(KEY_WAYPOINTS, null))
        nextWaypointId = (kept.maxOfOrNull { it.id } ?: 0L) + 1
        _state.update {
            it.copy(
                profiles = loadProfiles(),
                paceId = prefs.getString(KEY_PACE, PacingProfile.FLAT) ?: PacingProfile.FLAT,
                debugLog = TransferLog.debug,
                turnInstructions = prefs.getBoolean(KEY_TURNS, true),
                coordinateFormat = Coordinates.Format.values().firstOrNull { f -> f.name == prefs.getString(KEY_COORD_FORMAT, null) }
                    ?: Coordinates.Format.DECIMAL,
                units = units,
                waypoints = kept,
            )
        }
        refresh()
        // Waypoints not from a file are kept until sent or removed, also if Android closes the app.
        viewModelScope.launch {
            _state.map { WaypointStore.encode(it.waypoints) }.distinctUntilChanged().collect {
                prefs.edit().putString(KEY_WAYPOINTS, it).apply()
            }
        }
    }

    // ---- GPX ----

    /** Where a copy of the loaded file goes, for "Open in map app". */
    private var sharedCopy: File? = null

    private var loadJob: Job? = null

    /**
     * Reads a GPX file picked by the user or shared from another app, off the main thread. The
     * bytes are read at once, while the app still has permission to read a shared file. A send in
     * progress carries on; a file still being read gives way to this one.
     */
    fun loadGpx(uri: Uri) {
        val fileName = displayName(uri) ?: "route.gpx"
        val loadId = System.nanoTime()
        loadJob?.cancel()
        _state.update {
            it.edited().withoutFileAndSent().copy(
                gpx = LoadedGpx(fileName, loadId),
                previews = emptyList(),
                upload = it.upload?.takeIf { u -> !u.finished },
                locationProblem = false,
            )
        }
        show(Screen.REVIEW)
        loadJob = viewModelScope.launch {
            var bytes: ByteArray? = null
            val loaded = withContext(Dispatchers.IO) { readFile(uri, fileName, loadId) { bytes = it } }
            // Another file was opened, or this one closed, meanwhile.
            if (_state.value.gpx?.loadId != loadId) return@launch
            val content = bytes
            val format = loaded.format
            sharedCopy = if (content != null && format != null) {
                withContext(Dispatchers.IO) { writeSharedCopy(fileName, content, format) }
            } else {
                null
            }
            val fileWaypoints = loaded.gpx?.waypoints.orEmpty()
            // Many waypoints are usually points of interest, not all wanted on the watch.
            val tick = fileWaypoints.size <= MAX_TICKED_WAYPOINTS
            val drafts = fileWaypoints.map { w -> draft(w.name, w.point.latitude, w.point.longitude, w.point.elevation, tick, true) }
            _state.update { it.copy(gpx = loaded, waypoints = drafts + it.waypoints.filter { w -> !w.fromFile }, selectedWaypointId = null) }
            updatePreviews()
        }
    }

    /** Reads and parses a file; [onBytes] gets its content when it is a file the app knows. */
    private fun readFile(uri: Uri, fileName: String, loadId: Long, onBytes: (ByteArray) -> Unit): LoadedGpx {
        val resolver = getApplication<Application>().contentResolver
        return try {
            // The type the other app gave the file, for the log: apps label route files in many ways.
            val type = try {
                resolver.getType(uri)
            } catch (e: Exception) {
                null
            }
            val bytes = resolver.openInputStream(uri)?.use { RouteFiles.readAll(it) }
                ?: return LoadedGpx(fileName, loadId, problem = RouteFiles.Problem.NOT_READABLE)
            val result = RouteFiles.read(bytes, fileName)
            val gpx = result.file
            onBytes(bytes)
            TransferLog.i(TAG, "Read $fileName (${result.format}, type ${type ?: "none"}, ${bytes.size} bytes): " +
                "${gpx.items.size} tracks or routes, ${gpx.waypoints.size} waypoints")
            LoadedGpx(
                fileName, loadId, gpx,
                format = result.format,
                defaultNames = CourseBuilder.defaultNames(gpx.items, fileName),
                checked = gpx.items.indices.toSet(),
            )
        } catch (e: RouteFiles.ReadException) {
            TransferLog.w(TAG, "Could not read $fileName: ${e.problem}, ${e.message}")
            LoadedGpx(fileName, loadId, problem = e.problem)
        } catch (e: Exception) {
            TransferLog.w(TAG, "Could not read $fileName: $e")
            LoadedGpx(fileName, loadId, problem = RouteFiles.Problem.NOT_READABLE)
        } catch (e: OutOfMemoryError) {
            TransferLog.w(TAG, "Not enough memory for $fileName")
            LoadedGpx(fileName, loadId, problem = RouteFiles.Problem.TOO_LARGE)
        }
    }

    // ---- Waypoints ----

    private fun draft(name: String?, lat: Double, lon: Double, elevation: Double, checked: Boolean, fromFile: Boolean): WaypointDraft {
        val id = nextWaypointId++
        val clean = name?.trim()?.takeIf { it.isNotEmpty() }
            ?: getApplication<Application>().getString(R.string.waypoint_default_name, id.toInt())
        return WaypointDraft(id, CourseBuilder.shorten(clean, CourseBuilder.MAX_WAYPOINT_NAME_BYTES), lat, lon, elevation, checked, fromFile)
    }

    /** A location opened with the app from a map app ("Open with"), as a geo: link. */
    fun addGeoLink(link: String?) {
        val w = GeoUri.parse(link)
        TransferLog.i(TAG, "Location received" + if (w == null) " (not readable)" else "")
        TransferLog.d(TAG, "Location link: ${link ?: "none"}")
        if (w == null) {
            _state.update { it.copy(locationProblem = true) }
        } else {
            addWaypoint(w.name, w.point.latitude, w.point.longitude, w.point.elevation)
        }
        show(Screen.REVIEW)
    }

    /** Adds a waypoint typed in by hand or from a location; it stays until sent or removed. */
    fun addWaypoint(name: String?, lat: Double, lon: Double, elevation: Double) {
        val d = draft(name, lat, lon, elevation, true, false)
        _state.update { s -> s.editedWaypoint(d.id).let { it.copy(waypoints = it.waypoints + d, locationProblem = false, upload = it.upload?.takeIf { u -> !u.finished }) } }
        updatePreviews()
    }

    /** The name a new waypoint gets if none is typed. */
    fun nextWaypointName(): String = getApplication<Application>().getString(R.string.waypoint_default_name, nextWaypointId.toInt())

    /** Changes everything about a waypoint from the Edit waypoint dialog. */
    fun updateWaypoint(id: Long, name: String?, lat: Double, lon: Double, elevation: Double, alsoSaved: Boolean) {
        val old = _state.value.waypoints.firstOrNull { it.id == id } ?: return
        val clean = name?.trim()?.takeIf { it.isNotEmpty() }
            ?.let { CourseBuilder.shorten(it, CourseBuilder.MAX_WAYPOINT_NAME_BYTES) } ?: old.name
        val new = old.copy(name = clean, latitude = lat, longitude = lon, elevation = elevation, alsoSaved = alsoSaved)
        if (new == old) return
        // Changed after it was sent: the watch has the old version, so it counts as new.
        _state.update { s ->
            s.editedWaypoint(id).let { e -> e.copy(waypoints = e.waypoints.map { if (it.id == id) new.copy(checked = it.checked, sent = Sent.NO) else it }) }
        }
        updatePreviews()
    }

    /** Drawn routes share one setting, kept between files; other tracks are switched one by one. */
    fun setTurnInstructions(index: Int, on: Boolean) {
        val drawn = _state.value.previews.firstOrNull { it.index == index }?.drawn ?: return
        if (drawn) {
            prefs.edit().putBoolean(KEY_TURNS, on).apply()
            _state.update { it.edited().copy(turnInstructions = on) }
        } else {
            _state.update { s ->
                val g = s.gpx ?: return@update s
                s.edited().copy(gpx = g.copy(trackTurns = if (on) g.trackTurns + index else g.trackTurns - index))
            }
        }
    }

    fun toggleWaypoint(id: Long) {
        _state.update { s -> s.edited().copy(waypoints = s.waypoints.map { if (it.id == id) it.ticked(!it.checked) else it }) }
    }

    fun removeWaypoint(id: Long) {
        _state.update { s ->
            s.edited().copy(
                waypoints = s.waypoints.filter { it.id != id },
                selectedWaypointId = s.selectedWaypointId.takeIf { it != id },
            )
        }
        updatePreviews()
    }

    fun checkAllWaypoints(checked: Boolean) {
        _state.update { s -> s.edited().copy(waypoints = s.waypoints.map { it.ticked(checked) }) }
    }

    /** Opens the full-screen editor for a new waypoint. */
    fun openAddWaypoint() {
        _state.update { it.copy(editingId = null) }
        show(Screen.EDITOR)
    }

    /**
     * From the home screen: a waypoint on its own, unrelated to any route. Closes the open file,
     * with its tracks, routes and waypoints; waypoints typed or opened earlier stay until they are sent.
     * A send in progress carries on.
     */
    fun startNewWaypoint() {
        loadJob?.cancel()
        _state.update {
            val s = if (it.gpx != null) it.edited() else it
            s.withoutFileAndSent().copy(gpx = null, previews = emptyList(), locationProblem = false)
        }
        updatePreviews()
        openAddWaypoint()
    }

    /** Opens the full-screen editor for an existing waypoint. */
    fun openEditWaypoint(id: Long) {
        _state.update { it.copy(editingId = id) }
        show(Screen.EDITOR)
    }

    /**
     * Leaves the editor. After saving, the waypoint list is where the result is seen: from the
     * review screen that is a step back, from the home screen the review screen opens.
     */
    fun closeEditor(saved: Boolean) {
        if (_screen.value != Screen.EDITOR) return
        val s = _state.value
        when {
            saved && backStack.lastOrNull() != Screen.REVIEW -> _screen.value = Screen.REVIEW
            // The last waypoint removed and no file open: nothing left to review.
            s.gpx == null && s.waypoints.isEmpty() -> {
                backStack.clear()
                goTo(Screen.HOME)
            }
            else -> back()
        }
    }

    /** The name of the first track or route a waypoint lies on, or null. */
    fun routeOf(id: Long): String? = _state.value.previews.firstOrNull { id in it.onRouteIds }?.name

    fun setCoordinateFormat(format: Coordinates.Format) {
        prefs.edit().putString(KEY_COORD_FORMAT, format.name).apply()
        _state.update { it.copy(coordinateFormat = format) }
    }

    /** The saved units, or at the first start those of the phone's region. Called before anything else is saved. */
    private fun unitsAtStart(): UnitChoice {
        val usedBefore = listOf(KEY_PROFILES, KEY_PACE, KEY_WATCH_ADDRESS).any { prefs.contains(it) }
        val choice = UnitChoice.atStart(prefs.getString(KEY_UNITS, null), usedBefore, systemLocale(getApplication()))
        prefs.edit().putString(KEY_UNITS, choice.name).apply()
        return choice
    }

    fun setUnits(choice: UnitChoice) {
        prefs.edit().putString(KEY_UNITS, choice.name).apply()
        _state.update { it.copy(units = choice) }
    }

    private fun displayName(uri: Uri): String? = try {
        getApplication<Application>().contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    } catch (e: Exception) {
        null
    } ?: uri.lastPathSegment

    private var sharedFormat: RouteFiles.Format? = null

    /** A copy for "Open in map app", keeping the file's own format and a matching extension. */
    private fun writeSharedCopy(fileName: String, bytes: ByteArray, format: RouteFiles.Format): File? = try {
        val dir = File(getApplication<Application>().cacheDir, "shared").apply { mkdirs() }
        dir.listFiles()?.filter { !it.name.endsWith(".txt") }?.forEach { it.delete() }
        var safe = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val ext = when (format) {
            RouteFiles.Format.GPX -> ".gpx"
            RouteFiles.Format.KML -> ".kml"
            RouteFiles.Format.KMZ -> ".kmz"
            RouteFiles.Format.ALPINEQUEST_ROUTE -> ".rte"
            RouteFiles.Format.ALPINEQUEST_SET -> ".set"
        }
        if (!safe.lowercase().endsWith(ext)) safe += ext
        sharedFormat = format
        File(dir, safe).apply { writeBytes(bytes) }
    } catch (e: Exception) {
        TransferLog.w(TAG, "Could not keep a copy for map apps: $e")
        null
    }

    /** Hands the loaded file to a map app; null if there is no copy. */
    fun mapAppIntent(): Intent? {
        val file = sharedCopy ?: return null
        val app = getApplication<Application>()
        val uri = FileProvider.getUriForFile(app, app.packageName + ".logs", file)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, (sharedFormat ?: RouteFiles.Format.GPX).mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    /** Selects a track or route, on the map or in the list; a selected waypoint is let go. */
    fun focusItem(index: Int) {
        _state.update { s -> s.copy(gpx = s.gpx?.copy(focused = index), selectedWaypointId = null) }
    }

    /**
     * Selects a waypoint in the list. When it lies on a route, that route is selected too, so its
     * profile can show where the waypoint is: the route already selected if it is on that one.
     */
    fun selectWaypoint(id: Long) {
        _state.update { s ->
            val focused = s.gpx?.focused
            val route = s.previews.firstOrNull { it.index == focused && id in it.onRouteIds }
                ?: s.previews.firstOrNull { id in it.onRouteIds }
            s.copy(
                selectedWaypointId = id,
                gpx = if (route != null) s.gpx?.copy(focused = route.index) else s.gpx,
            )
        }
    }

    fun toggleItem(index: Int) {
        _state.update { s ->
            val g = s.gpx ?: return@update s
            val checked = if (index in g.checked) g.checked - index else g.checked + index
            s.edited().copy(gpx = g.copy(checked = checked))
        }
    }

    /** Sets the name of the focused item, shortened to what the watch shows. */
    fun setName(value: String) {
        val shortened = CourseBuilder.shorten(value, CourseBuilder.MAX_NAME_BYTES)
        _state.update { s ->
            val g = s.gpx ?: return@update s
            val before = g.names[g.focused] ?: g.defaultNames.getOrNull(g.focused)
            (if (shortened == before) s else s.edited()).copy(gpx = g.copy(names = g.names + (g.focused to shortened)))
        }
        updatePreviews()
    }

    fun setPace(id: String) {
        prefs.edit().putString(KEY_PACE, id).apply()
        _state.update { (if (it.paceId == id) it else it.edited()).copy(paceId = id) }
        updatePreviews()
    }

    // ---- pacing profiles ----

    /**
     * The saved profiles. The first time, the standard ones, with the break allowance and the
     * Custom pace of earlier versions carried over, so expected times stay the same.
     */
    private fun loadProfiles(): List<PacingProfile> {
        val stored = PacingProfile.decode(prefs.getString(KEY_PROFILES, null))
        if (stored.isNotEmpty()) {
            // Pro is no longer standard: dropped if unchanged, otherwise kept as the user's own.
            val proName = getApplication<Application>().getString(R.string.pace_PRO)
            val updated = PacingProfile.withoutRetired(stored, proName)
            if (updated !== stored) prefs.edit().putString(KEY_PROFILES, PacingProfile.encode(updated)).apply()
            keepChosenProfile(updated)
            return updated
        }
        val breaks = prefs.getInt(KEY_BREAKS, 0)
        val list = PacingProfile.standard(breaks).toMutableList()
        if (prefs.contains(KEY_CUSTOM_UP) || prefs.getString(KEY_PACE, null) == PacingProfile.CUSTOM) {
            list += PacingProfile(
                PacingProfile.CUSTOM, null, prefs.getFloat(KEY_CUSTOM_KMH, 4.5f).toDouble(), true,
                prefs.getInt(KEY_CUSTOM_UP, 350), prefs.getInt(KEY_CUSTOM_DOWN, 600), breaks,
            )
        }
        prefs.edit()
            .putString(KEY_PROFILES, PacingProfile.encode(list))
            .remove(KEY_CUSTOM_UP).remove(KEY_CUSTOM_DOWN).remove(KEY_CUSTOM_KMH).remove(KEY_BREAKS)
            .apply()
        keepChosenProfile(list)
        return list
    }

    /** A chosen profile that is gone (the retired Pro): SAC instead, the nearest in pace. */
    private fun keepChosenProfile(list: List<PacingProfile>) {
        val id = prefs.getString(KEY_PACE, null) ?: return
        if (list.none { it.id == id }) {
            val next = list.firstOrNull { it.id == PacingProfile.SAC } ?: list.first()
            prefs.edit().putString(KEY_PACE, next.id).apply()
        }
    }

    private fun saveProfiles(list: List<PacingProfile>) {
        prefs.edit().putString(KEY_PROFILES, PacingProfile.encode(list)).apply()
        _state.update { s ->
            // The chosen profile may be gone: then the first one.
            val paceId = if (list.any { it.id == s.paceId }) s.paceId else list.first().id
            val new = s.copy(profiles = list, paceId = paceId)
            // Only a change to the profile in use changes the open courses.
            val same = PacingProfile.encode(listOf(new.profile)) == PacingProfile.encode(listOf(s.profile))
            if (same || s.gpx == null) new else new.edited()
        }
        prefs.edit().putString(KEY_PACE, _state.value.paceId).apply()
        updatePreviews()
    }

    fun openProfiles() = show(Screen.PROFILES)

    /** Opens the profile editor; null for a new profile. */
    fun openProfile(id: String?) {
        _state.update { it.copy(editingProfileId = id) }
        show(Screen.PROFILE_EDIT)
    }

    /** Saves the editor's profile: replaces the one being edited, or adds a new one at the end. */
    fun saveProfile(profile: PacingProfile) {
        val list = _state.value.profiles
        val index = list.indexOfFirst { it.id == profile.id }
        saveProfiles(if (index >= 0) list.toMutableList().also { it[index] = profile } else list + profile)
        back()
    }

    /** A new id for a profile being added. */
    fun newProfileId(): String = PacingProfile.newId(_state.value.profiles)

    /** Removes a profile; the last one stays. */
    fun removeProfile(id: String) {
        val list = _state.value.profiles
        if (list.size <= 1) return
        saveProfiles(list.filter { it.id != id })
        back()
    }

    fun resetProfiles() = saveProfiles(PacingProfile.resetStandard(_state.value.profiles))

    fun setDebugLog(on: Boolean) {
        TransferLog.setDebug(on)
        _state.update { it.copy(debugLog = on) }
    }

    /** The name an item goes to the watch with: the user's, else the default. */
    private fun nameFor(loaded: LoadedGpx, index: Int, item: GpxFile.Item): String =
        loaded.names[index]?.trim()?.takeIf { it.isNotEmpty() }
            ?: loaded.defaultNames.getOrNull(index)
            ?: CourseBuilder.courseName(item, loaded.fileName)

    /**
     * @param s     the state to build from: the current one, or the one when Send was pressed
     * @param named waypoints offered as named points; the ones on the route go into the course
     */
    private fun buildCourse(s: UiState, index: Int, startMillis: Long, named: List<WaypointDraft>): CourseBuilder.Course? {
        val loaded = s.gpx ?: return null
        val item = loaded.gpx?.items?.getOrNull(index) ?: return null
        return try {
            CourseBuilder.build(
                item, nameFor(loaded, index, item), s.profile.toPace(), s.profile.breakMinutes, startMillis,
                s.turnInstructions, index in loaded.trackTurns,
                named.map { CoursePoints.Named(it.name, it.latitude, it.longitude) },
            )
        } catch (e: IllegalArgumentException) {
            TransferLog.w(TAG, "Cannot convert item $index: ${e.message}")
            null
        }
    }

    private var previewJob: Job? = null

    /** Converts every item again; a newer call cancels an older one, so typing a name stays smooth. */
    private fun updatePreviews() {
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            delay(120)
            val s = _state.value
            val items = s.gpx?.gpx?.items.orEmpty()
            val waypoints = s.waypoints
            val count = items.size
            // One projection for everything, so all tracks, routes and waypoints can be drawn together.
            val centre = withContext(Dispatchers.Default) {
                val extra = waypoints.map { GpxFile.Point(it.latitude, it.longitude, Double.NaN) }
                RouteShape.centre(items, extra)
            }
            val projection = RouteShape.of(emptyList(), 2, 2, centre[0], centre[1])
            val previews = withContext(Dispatchers.Default) {
                (0 until count).mapNotNull { i ->
                    // All waypoints, ticked or not, to show which lie on the route.
                    buildCourse(s, i, System.currentTimeMillis(), waypoints)?.let { c ->
                        val shape = RouteShape.of(items[i].points, MAX_LINE_POINTS, MAX_PROFILE_POINTS, centre[0], centre[1])
                        CoursePreview(
                            i, c.name, c.distanceM, c.ascentM, c.descentM, c.hasElevation, c.heightsIncomplete, c.seconds, c.points.size, shape,
                            drawn = c.drawn, turnsFound = c.turnsFound, onRouteIds = c.onRoute.map { k -> waypoints[k].id },
                            onRouteAlongM = c.onRoute.indices.associate { j -> waypoints[c.onRoute[j]].id to c.onRouteAlongM[j] },
                        )
                    }
                }
            }
            // Not for a file that was opened or closed meanwhile.
            _state.update { if (it.gpx?.loadId == s.gpx?.loadId) it.copy(previews = previews, projection = projection) else it }
        }
    }

    /**
     * Sends everything ticked: each track and route as a course, one after another, then all
     * ticked waypoints together as one locations file. Connects first if needed.
     */
    fun sendChecked() {
        val s = _state.value
        if (s.sending) return
        // The second tap of a double tap on Done, whose place Send takes.
        if (System.nanoTime() - dismissedAt < DOUBLE_TAP_NS) return
        // Counted like the Send button: every ticked waypoint, also those that go inside a route.
        val b = SendBatch(s, summary(s.checkedCourses, s.checkedWaypoints.size), nextBatchId++)
        if (!b.hasMore) return
        batch = b
        if (s.phase != Phase.READY || connection == null) {
            _state.update { it.copy(sendWhenReady = true, upload = null, changedWhileSending = false) }
            if (!connect()) dropBatch(null)
            return
        }
        _state.update { it.copy(changedWhileSending = false) }
        sendNext()
    }

    /** "2 routes · 3 waypoints", "1 route", "3 waypoints", as the screens say it. */
    fun summary(courses: Int, waypoints: Int): String {
        val res = getApplication<Application>().resources
        val parts = mutableListOf<String>()
        if (courses > 0) parts += res.getQuantityString(R.plurals.n_routes, courses, courses)
        if (waypoints > 0) parts += res.getQuantityString(R.plurals.n_waypoints, waypoints, waypoints)
        return parts.joinToString(" · ")
    }

    /** Done was tapped: the message goes and Send comes back, with everything as it was. */
    fun dismissSent() {
        if (!_state.value.allSent) return
        dismissedAt = System.nanoTime()
        _state.update { it.copy(upload = null) }
    }

    private fun sendNext() {
        val b = batch ?: return
        val job = b.next() ?: return
        viewModelScope.launch {
            val prepared = withContext(Dispatchers.Default) { prepare(job, b.snapshot) }
            if (batch !== b) return@launch // stopped meanwhile
            if (prepared == null) {
                endBatch(b, false, WatchConnection.FAIL_CONVERT)
                return@launch
            }
            val (name, file, subType) = prepared
            _state.update { it.copy(upload = uploadState(b, name, file.size), sendWhenReady = false) }
            val c = connection
            if (c == null) endBatch(b, false, WatchConnection.FAIL_LOST) else c.sendFile(file, subType)
        }
    }

    private fun uploadState(b: SendBatch, name: String, bytes: Int) = UploadState(
        name, 0, bytes, position = b.position, count = b.size, summary = b.summary,
        withWaypoints = b.withWaypoints, withCourses = b.withCourses, batchId = b.id,
    )

    /** Ends a batch and says how it went; after a stop halfway, what did arrive is unticked. */
    private fun endBatch(b: SendBatch, success: Boolean, error: String?) {
        if (batch !== b) return
        batch = null
        _state.update { s ->
            val upload = s.upload?.takeIf { it.batchId == b.id } ?: uploadState(b, b.summary, 0)
            val ended = s.copy(upload = upload.copy(finished = true, success = success, error = error), sendWhenReady = false)
            if (success) ended else ended.withSentUnticked(b.done, b.snapshot)
        }
    }

    /** Gives up the batch, if any. One still waiting for the connection leaves no message of its own. */
    private fun dropBatch(error: String?) {
        val b = batch ?: return
        if (b.started) {
            endBatch(b, false, error)
        } else {
            batch = null
            _state.update { it.copy(sendWhenReady = false) }
        }
    }

    /** The watch confirmed or refused a file: on to the next, or done. */
    private fun onFileFinished(success: Boolean, error: String?) {
        val b = batch ?: return
        if (!success) {
            endBatch(b, false, error)
            return
        }
        val job = b.currentDone() ?: return
        _state.update { it.withSent(job, b.snapshot) }
        if (b.hasMore) sendNext() else endBatch(b, true, null)
    }

    /** The name shown while sending, the file and its FIT subtype; null if it cannot be built. */
    private fun prepare(job: SendJob, s: UiState): Triple<String, ByteArray, Int>? = when (job) {
        is SendJob.Course -> buildCourse(s, job.index, System.currentTimeMillis(), s.checkedWaypoints)?.let { course ->
            val file = course.toFit()
            val named = course.coursePoints.count { it.name != null }
            TransferLog.i(TAG, "Sending a course: ${course.points.size} points, " +
                "${"%.2f".format(Locale.ROOT, course.distanceM / 1000)} km, pace ${s.profile.id}, " +
                "breaks ${s.profile.breakMinutes} min/h, ${course.seconds} s, " +
                "${if (course.drawn) "drawn" else "track"}, ${course.coursePoints.size - named} turns, $named named points, ${file.size} bytes")
            TransferLog.d(TAG, "Course name: \"${course.name}\"")
            Triple(course.name, file, WatchConnection.FIT_SUBTYPE_COURSE)
        }
        is SendJob.Waypoints -> {
            val list = s.waypoints.filter { it.id in job.ids }
            if (list.isEmpty()) {
                null
            } else {
                val file = LocationFile.build(
                    list.map { LocationFile.Waypoint(it.name, it.latitude, it.longitude, it.elevation) },
                    CourseBuilder.PRODUCT_NAME, System.currentTimeMillis(), 1,
                )
                TransferLog.i(TAG, "Sending ${list.size} waypoints, ${file.size} bytes")
                TransferLog.d(TAG, "Waypoint names: ${list.joinToString { it.name }}")
                val name = if (list.size == 1) list[0].name else summary(0, list.size)
                Triple(name, file, WatchConnection.FIT_SUBTYPE_LOCATION)
            }
        }
    }

    private fun hasPermission(): Boolean =
        Build.VERSION.SDK_INT < 31 ||
            ContextCompat.checkSelfPermission(getApplication(), Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    /** Re-reads permission, Bluetooth state and the saved watch, for example after returning to the app. */
    fun refresh() {
        val permission = hasPermission()
        val adapter = bluetoothManager?.adapter
        val on = adapter?.isEnabled == true
        val saved = prefs.getString(KEY_WATCH_ADDRESS, null)
        val watch = if (permission && saved != null) {
            bondedWatches().firstOrNull { it.address == saved }
                ?: BondedWatch(saved, prefs.getString(KEY_WATCH_NAME, saved) ?: saved, true)
        } else {
            null
        }
        _state.update { it.copy(hasPermission = permission, bluetoothOn = on, watch = watch) }
    }

    /** Bonded Bluetooth LE devices, Garmin-looking ones first. Nothing is scanned. */
    fun bondedWatches(): List<BondedWatch> {
        if (!hasPermission()) return emptyList()
        val devices = try {
            bluetoothManager?.adapter?.bondedDevices.orEmpty()
        } catch (e: SecurityException) {
            emptySet()
        }
        return devices
            .filter { it.type != BluetoothDevice.DEVICE_TYPE_CLASSIC }
            .map { device ->
                val name = device.name ?: device.address
                val garminService = device.uuids?.any { it.uuid in WatchConnection.GARMIN_SERVICES } == true
                BondedWatch(device.address, name, garminService || GARMIN_NAMES.containsMatchIn(name))
            }
            .sortedWith(compareByDescending<BondedWatch> { it.looksGarmin }.thenBy { it.name.lowercase() })
    }

    fun selectWatch(watch: BondedWatch) {
        disconnect()
        prefs.edit().putString(KEY_WATCH_ADDRESS, watch.address).putString(KEY_WATCH_NAME, watch.name).apply()
        TransferLog.i(TAG, "Watch chosen")
        TransferLog.d(TAG, "Watch: ${watch.name} (${watch.address})")
        // Another watch does not have it yet: Send comes back.
        _state.update { (if (it.watch?.address == watch.address) it else it.edited()).copy(watch = watch, phase = Phase.IDLE, phaseDetail = null, report = null) }
    }

    /** Bluetooth was turned on or off, for example from the notification shade. */
    fun onBluetoothChanged(on: Boolean) {
        if (!on) disconnect()
        onForeground()
    }

    /** Starts a new connection; false when that is not possible now. */
    fun connect(): Boolean {
        val watch = _state.value.watch ?: return false
        if (!hasPermission()) return false
        val adapter = bluetoothManager?.adapter ?: return false
        if (!adapter.isEnabled) {
            refresh()
            return false
        }
        closeConnection()
        val device = adapter.getRemoteDevice(watch.address)
        val hostName = adapter.name?.takeIf { it.isNotBlank() } ?: "OffGrid Courses"
        _state.update { it.copy(phase = Phase.CONNECTING, phaseDetail = null, report = WatchReport()) }
        val token = Any()
        connectionToken = token
        connection = WatchConnection(getApplication(), device, hostName, object : WatchConnection.Listener {
            override fun onPhase(phase: WatchConnection.Phase, detail: String?) {
                if (connectionToken !== token) return
                val mapped = when (phase) {
                    WatchConnection.Phase.CONNECTING -> Phase.CONNECTING
                    WatchConnection.Phase.WAITING -> Phase.WAITING
                    WatchConnection.Phase.HANDSHAKE -> Phase.HANDSHAKE
                    WatchConnection.Phase.READY -> Phase.READY
                    WatchConnection.Phase.DISCONNECTED -> Phase.DISCONNECTED
                    WatchConnection.Phase.FAILED -> Phase.FAILED
                }
                _state.update {
                    // Keep a failure visible after the connection has closed.
                    if (it.phase == Phase.FAILED && mapped == Phase.DISCONNECTED) it
                    else it.copy(
                        phase = mapped,
                        phaseDetail = detail,
                        sendWhenReady = it.sendWhenReady && mapped != Phase.FAILED && mapped != Phase.DISCONNECTED,
                    )
                }
                // The batch is only touched on the main thread.
                viewModelScope.launch {
                    if (connectionToken !== token) return@launch
                    if (mapped == Phase.READY && batch?.started == false) sendNext()
                    if (mapped == Phase.FAILED || mapped == Phase.DISCONNECTED) dropBatch(WatchConnection.FAIL_LOST)
                }
            }

            override fun onLink(description: String, mtu: Int) {
                if (connectionToken !== token) return
                _state.update { it.copy(report = (it.report ?: WatchReport()).copy(link = description, mtu = mtu)) }
            }

            override fun onDeviceInfo(info: WatchSession.DeviceInfo) {
                if (connectionToken !== token) return
                _state.update { it.copy(report = (it.report ?: WatchReport()).copy(info = info)) }
            }

            override fun onCapabilities(capabilities: Set<GarminCapability>) {
                if (connectionToken !== token) return
                _state.update { it.copy(report = (it.report ?: WatchReport()).copy(capabilities = capabilities.sorted())) }
            }

            override fun onFileTypes(types: List<WatchSession.FileTypeEntry>) {
                if (connectionToken !== token) return
                // Only noted: a refusal is reported when it comes, as the list may not be complete.
                if (types.none { it.isCourse }) TransferLog.w(TAG, "The watch does not list courses among its file types")
                _state.update { it.copy(report = (it.report ?: WatchReport()).copy(fileTypes = types)) }
            }

            override fun onUploadProgress(sentBytes: Int, totalBytes: Int) {
                if (connectionToken !== token) return
                _state.update { s -> s.copy(upload = s.upload?.copy(sentBytes = sentBytes, totalBytes = totalBytes)) }
            }

            override fun onUploadFinished(success: Boolean, error: String?) {
                if (connectionToken !== token) return
                TransferLog.i(TAG, if (success) "Upload complete" else "Upload failed: $error")
                viewModelScope.launch {
                    if (connectionToken === token) onFileFinished(success, error)
                }
            }
        }).also { it.connect() }
        return true
    }

    /** Ends the connection on request; also stops a send, under way or waiting for it. */
    fun disconnect() {
        dropBatch(WatchConnection.FAIL_STOPPED)
        closeConnection()
    }

    private fun closeConnection() {
        val old = connection ?: return
        connectionToken = null
        connection = null
        old.disconnect()
        _state.update {
            if (it.phase == Phase.FAILED) it else it.copy(phase = Phase.DISCONNECTED, phaseDetail = null)
        }
    }

    override fun onCleared() {
        disconnect()
    }

    companion object {
        private const val TAG = "App"
        private const val KEY_WATCH_ADDRESS = "watch_address"
        private const val KEY_WATCH_NAME = "watch_name"
        private const val KEY_PACE = "pace"
        private const val KEY_CUSTOM_UP = "custom_up"
        private const val KEY_CUSTOM_DOWN = "custom_down"
        private const val KEY_CUSTOM_KMH = "custom_kmh"
        private const val KEY_BREAKS = "break_minutes"
        private const val KEY_PROFILES = "pacing_profiles"
        private const val KEY_COORD_FORMAT = "coordinate_format"
        private const val KEY_TURNS = "turn_instructions"
        private const val DOUBLE_TAP_NS = 500_000_000L
        private const val KEY_UNITS = "units"
        private const val KEY_WAYPOINTS = "waypoints"

        /** A file with more waypoints than this opens with none ticked. */
        const val MAX_TICKED_WAYPOINTS = 25
        private const val MAX_LINE_POINTS = 600
        private const val MAX_PROFILE_POINTS = 300

        /** Garmin product families, to sort likely watches first. Only a hint; any device can be picked. */
        private val GARMIN_NAMES = Regex(
            "garmin|forerunner|f[eē]nix|epix|enduro|instinct|venu|v[ií]vo|edge|descent|tactix|quatix|marq|approach|lily|gpsmap|montana|etrex|inreach|swim|\\bd2\\b",
            RegexOption.IGNORE_CASE,
        )
    }
}
