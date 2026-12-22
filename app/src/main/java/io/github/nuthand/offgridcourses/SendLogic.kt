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

/** One upload in a batch. */
internal sealed interface SendJob {
    data class Course(val index: Int) : SendJob
    data class Waypoints(val ids: List<Long>) : SendJob
}

/**
 * What one press of Send sends. It keeps the state of that moment, so opening another file, adding
 * a waypoint or unticking something meanwhile changes nothing about what is on its way.
 */
internal class SendBatch(val snapshot: UiState, val summary: String, val id: Long) {
    private val jobs = ArrayDeque(jobsFor(snapshot))
    val size = jobs.size
    val withCourses = jobs.any { it is SendJob.Course }
    val withWaypoints = jobs.any { it is SendJob.Waypoints }

    /** False while waiting for the connection: then nothing was sent and nothing needs reporting. */
    var started = false
        private set
    var current: SendJob? = null
        private set
    val done = mutableListOf<SendJob>()

    /** 1 for the first file. */
    val position: Int get() = size - jobs.size
    val hasMore: Boolean get() = jobs.isNotEmpty()

    fun next(): SendJob? {
        started = true
        current = jobs.removeFirstOrNull()
        return current
    }

    /** The current file arrived. */
    fun currentDone(): SendJob? {
        val job = current ?: return null
        done += job
        current = null
        return job
    }

    companion object {
        /** Each ticked track and route as a course, then all ticked waypoints together. */
        fun jobsFor(s: UiState): List<SendJob> {
            val courses = s.gpx?.checked.orEmpty().sorted().filter { i -> s.previews.any { it.index == i } }
            val waypoints = s.waypointsToSend
            return courses.map { SendJob.Course(it) } +
                if (waypoints.isEmpty()) emptyList() else listOf(SendJob.Waypoints(waypoints.map { it.id }))
        }
    }
}

/** Whether a waypoint added by hand has reached the watch, and how. */
enum class Sent {
    NO,
    /** As a named point in a course of the open file: it stays with that file. */
    INSIDE,
    /** As a saved location: it stays in sight until the user leaves for the home screen. */
    SAVED,
}

/**
 * Notes what arrived. Waypoints added by hand are marked, and stay in the list for now; one that
 * was changed while it was being sent is not, as the watch has the old version. When something was
 * changed meanwhile, Send comes back at once, so what is already saved is unticked.
 */
internal fun UiState.withSent(job: SendJob, snapshot: UiState): UiState {
    val how = if (job is SendJob.Waypoints) Sent.SAVED else Sent.INSIDE
    val ids = when (job) {
        is SendJob.Waypoints -> job.ids.toSet()
        is SendJob.Course -> {
            val onRoute = snapshot.previews.firstOrNull { it.index == job.index }?.onRouteIds.orEmpty()
            // One that is to be saved as well is only done once that has happened.
            snapshot.checkedWaypoints.filter { it.id in onRoute && !it.alsoSaved }.map { it.id }.toSet()
        }
    }
    return copy(
        waypoints = waypoints.map { w ->
            if (w.fromFile || w.id !in ids || !w.sameAs(snapshot)) w
            else w.copy(sent = how, checked = w.checked && !(how == Sent.SAVED && changedWhileSending))
        },
    )
}

/**
 * Something about what would be sent was changed: Send comes back after a finished send. While
 * sending it is remembered, so that Send is there as soon as the batch is done.
 */
internal fun UiState.edited(): UiState = when {
    sending -> copy(changedWhileSending = true)
    allSent -> copy(upload = null)
    else -> this
}

/** A waypoint was added or changed: the others already saved on the watch are unticked, not sent twice. */
internal fun UiState.editedWaypoint(id: Long): UiState = edited().let { s ->
    s.copy(waypoints = s.waypoints.map { if (it.sent == Sent.SAVED && it.id != id) it.copy(checked = false) else it })
}

/** Ticked by the user: one that was sent before is to be sent again, so it counts as new. */
internal fun WaypointDraft.ticked(on: Boolean): WaypointDraft =
    if (on && !checked) copy(checked = true, sent = Sent.NO) else copy(checked = on)

/** Without what belongs to the open file, and without the waypoints that are done. */
internal fun UiState.withoutFileAndSent(): UiState = withWaypoints { !it.fromFile && it.sent == Sent.NO }

/** On to the home screen: saved waypoints are done. Those inside a course stay while its file is open. */
internal fun UiState.leftForHome(): UiState {
    val s = withWaypoints { it.sent == Sent.NO || (it.sent == Sent.INSIDE && gpx != null) }
    return if (allSent && s.gpx == null && s.waypoints.isEmpty()) s.copy(upload = null) else s
}

private fun UiState.withWaypoints(keep: (WaypointDraft) -> Boolean): UiState {
    val left = waypoints.filter(keep)
    return copy(waypoints = left, selectedWaypointId = selectedWaypointId?.takeIf { id -> left.any { it.id == id } })
}

/**
 * After a batch stopped halfway: what did arrive is unticked, so sending again sends only the rest.
 * That goes for the sent courses, and for the waypoints that went inside them.
 */
internal fun UiState.withSentUnticked(done: List<SendJob>, snapshot: UiState): UiState {
    val sent = done.filterIsInstance<SendJob.Course>().map { it.index }.toSet()
    val loaded = gpx
    if (sent.isEmpty() || loaded == null || loaded.loadId != snapshot.gpx?.loadId) return this
    val s = copy(gpx = loaded.copy(checked = loaded.checked - sent))
    val inside = snapshot.previews.filter { it.index in sent }.flatMap { it.onRouteIds }.toSet()
    val stillOnRoute = s.onCheckedRoutes
    return s.copy(
        waypoints = s.waypoints.map { w ->
            val arrived = w.checked && !w.alsoSaved && w.id in inside && w.id !in stillOnRoute && w.sameAs(snapshot)
            if (arrived) w.copy(checked = false) else w
        },
    )
}

/** Unchanged since [snapshot], ticks aside. */
private fun WaypointDraft.sameAs(snapshot: UiState): Boolean =
    snapshot.waypoints.firstOrNull { it.id == id }?.copy(checked = checked, sent = sent) == this
