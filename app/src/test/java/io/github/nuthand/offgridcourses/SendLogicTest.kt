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

import io.github.nuthand.offgridcourses.course.RouteShape
import io.github.nuthand.offgridcourses.gpx.RouteFiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** What is sent, and what stays ticked or in the list afterwards. */
class SendLogicTest {
    private val file = RouteFiles.read(javaClass.getResourceAsStream("/gpx/swiss-two-tracks.gpx")!!.readBytes(), "two.gpx").file

    private fun preview(index: Int, vararg onRoute: Long) = CoursePreview(
        index, "Course $index", 1000.0, 0.0, 0.0, false, seconds = 600, points = 10,
        shape = RouteShape.of(emptyList(), 2, 2), onRouteIds = onRoute.toList(),
    )

    private fun waypoint(id: Long, checked: Boolean = true, fromFile: Boolean = false, alsoSaved: Boolean = false) =
        WaypointDraft(id, "W$id", 46.0 + id / 100.0, 8.0, Double.NaN, checked, fromFile, alsoSaved)

    /** Two courses; waypoint 1 on the first, 2 on both, 3 on the first and saved too, 4 on neither. */
    private val state = UiState(
        gpx = LoadedGpx("two.gpx", 7, file, checked = setOf(0, 1)),
        previews = listOf(preview(0, 1, 2, 3), preview(1, 2)),
        waypoints = listOf(waypoint(1), waypoint(2), waypoint(3, alsoSaved = true), waypoint(4)),
    )

    @Test
    fun coursesFirstThenWaypointsTogether() {
        val batch = SendBatch(state, "", 1)
        assertEquals(3, batch.size)
        assertEquals(SendJob.Course(0), batch.next())
        assertEquals(1, batch.position)
        batch.currentDone()
        assertEquals(SendJob.Course(1), batch.next())
        batch.currentDone()
        assertEquals(SendJob.Waypoints(listOf(3L, 4L)), batch.next())
        assertFalse(batch.hasMore)
        assertEquals(3, batch.position)
    }

    @Test
    fun nothingTickedIsNothingToSend() {
        val none = state.copy(gpx = state.gpx!!.copy(checked = emptySet()), waypoints = emptyList())
        assertFalse(SendBatch(none, "", 1).hasMore)
    }

    @Test
    fun afterAStopOnlyTheRestStaysTicked() {
        val after = state.withSentUnticked(listOf(SendJob.Course(0)), state)
        assertEquals(setOf(1), after.gpx!!.checked)
        // 1 went inside the first course; 2 is still needed for the second; 3 is still to be saved.
        assertEquals(listOf(2L, 3L, 4L), after.checkedWaypoints.map { it.id })
        assertEquals(listOf(SendJob.Course(1), SendJob.Waypoints(listOf(3L, 4L))), SendBatch.jobsFor(after))
    }

    @Test
    fun anotherFileOpenedMeanwhileIsLeftAlone() {
        val other = state.copy(gpx = state.gpx!!.copy(loadId = 8))
        assertSame(other, other.withSentUnticked(listOf(SendJob.Course(0)), state))
    }

    private val done = state.copy(upload = UploadState("x", finished = true, success = true))

    @Test
    fun sentWaypointsStayInSightUntilTheHomeScreen() {
        val before = state.copy(waypoints = listOf(waypoint(1), waypoint(2, fromFile = true), waypoint(3), waypoint(4)))
        val now = before.copy(waypoints = before.waypoints.map { if (it.id == 3L) it.copy(name = "New name") else it } + waypoint(5))
        val after = now.withSent(SendJob.Waypoints(listOf(1, 2, 3)), before)
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), after.waypoints.map { it.id })
        // From the file, changed meanwhile or not sent: they stay.
        assertEquals(listOf(1L), after.waypoints.filter { it.sent == Sent.SAVED }.map { it.id })
        assertEquals(listOf(2L, 3L, 4L, 5L), after.leftForHome().waypoints.map { it.id })
        // Sent ones are not kept for the next start.
        assertEquals(listOf(3L, 4L, 5L), WaypointStore.decode(WaypointStore.encode(after.waypoints)).map { it.id })
    }

    @Test
    fun aWaypointInsideACourseStaysWithItsFile() {
        val after = state.withSent(SendJob.Course(0), state)
        assertEquals(listOf(Sent.INSIDE, Sent.INSIDE, Sent.NO, Sent.NO), after.waypoints.map { it.sent })
        assertEquals(4, after.leftForHome().waypoints.size)
        assertEquals(listOf(3L, 4L), after.withoutFileAndSent().waypoints.map { it.id })
    }

    @Test
    fun sendComesBackWhenSomethingChanges() {
        assertTrue(done.allSent)
        assertFalse(done.edited().allSent)
        // A failure stays on screen: Send is there already.
        val failed = state.copy(upload = UploadState("x", finished = true, success = false, error = "lost"))
        assertSame(failed, failed.edited())
        // While sending it is remembered instead.
        val busy = state.copy(upload = UploadState("x"))
        assertTrue(busy.edited().changedWhileSending)
        assertEquals(busy.upload, busy.edited().upload)
    }

    @Test
    fun aNewWaypointDoesNotTakeTheSentOnesAlongAgain() {
        val sent = done.copy(waypoints = listOf(waypoint(1).copy(sent = Sent.SAVED), waypoint(2).copy(sent = Sent.SAVED), waypoint(3)))
        assertEquals(listOf(3L), sent.editedWaypoint(9).checkedWaypoints.map { it.id })
        // Also when Done was tapped first.
        assertEquals(listOf(3L), sent.copy(upload = null).editedWaypoint(9).checkedWaypoints.map { it.id })
        // Ticked again on purpose: that one does go again.
        val again = sent.copy(waypoints = sent.waypoints.map { if (it.id == 1L) it.ticked(false).ticked(true) else it })
        assertEquals(listOf(1L, 3L), again.editedWaypoint(9).checkedWaypoints.map { it.id })
        // Correcting a sent one keeps that one ticked.
        assertEquals(listOf(2L, 3L), sent.editedWaypoint(2).checkedWaypoints.map { it.id })
    }

    @Test
    fun waypointsSurviveARestart() {
        val list = listOf(
            WaypointDraft(3, "Hütte\tam See", 47.123456789, -8.5, 1234.5, true, false, true),
            WaypointDraft(9, "Bivak", -33.0, 151.2, Double.NaN, false, false),
            WaypointDraft(10, "From the file", 1.0, 1.0, Double.NaN, true, true),
        )
        val back = WaypointStore.decode(WaypointStore.encode(list))
        assertEquals(listOf(list[0].copy(name = "Hütte am See"), list[1]), back)
        assertTrue(WaypointStore.decode(null).isEmpty())
        assertTrue(WaypointStore.decode(WaypointStore.encode(emptyList())).isEmpty())
        assertEquals(1, WaypointStore.decode("nonsense\n1\t95\t8\t\t1\t0\tToo far north\n2\t45\t8\t\t1\t0\tGood").size)
    }
}
