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
package io.github.nuthand.offgridcourses.course;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import io.github.nuthand.offgridcourses.fit.CourseFile;
import io.github.nuthand.offgridcourses.gpx.GpxFile;
import io.github.nuthand.offgridcourses.gpx.RouteFiles;
import io.github.nuthand.offgridcourses.gpx.RouteFilesTest;

/** Turn instructions on drawn routes, and waypoints on the route as named points. */
public class CoursePointsTest {

    private static GpxFile.Item item(final String file) throws Exception {
        return RouteFiles.read(RouteFilesTest.bytes(file), file).file.items.get(0);
    }

    @Test
    public void drawnRoutesGetTurnsOtherTracksWhenSwitchedOn() throws Exception {
        final CourseBuilder.Course clariden = CourseBuilder.build(item("clariden.rte"), "C", Pace.DAV, 0, 1796900000000L,
                true, new ArrayList<CoursePoints.Named>());
        assertTrue(clariden.drawn);
        assertEquals(17, clariden.turnsFound);
        assertEquals(17, clariden.coursePoints.size());
        // The Swiss Maps drawing is a track, but its points are far apart.
        final CourseBuilder.Course swiss = CourseBuilder.build(item("swiss-two-tracks.gpx"), "S", Pace.DAV, 0, 1796900000000L,
                true, new ArrayList<CoursePoints.Named>());
        assertTrue(swiss.drawn);
        assertTrue(swiss.turnsFound > 0);
        for (final String recorded : new String[]{"laliderertal.gpx", "weissseespitz.gpx"}) {
            // Other tracks: turns are found, but only included when switched on for that track.
            final CourseBuilder.Course c = CourseBuilder.build(item(recorded), "R", Pace.DAV, 0, 1796900000000L,
                    true, new ArrayList<CoursePoints.Named>());
            assertTrue(recorded, !c.drawn);
            assertTrue(recorded, c.turnsFound > 0);
            assertEquals(0, c.coursePoints.size());
            final CourseBuilder.Course on = CourseBuilder.build(item(recorded), "R", Pace.DAV, 0, 1796900000000L,
                    true, true, new ArrayList<CoursePoints.Named>());
            assertEquals(c.turnsFound, on.coursePoints.size());
        }
        // The track switch does not touch a drawn route.
        final CourseBuilder.Course routeOff = CourseBuilder.build(item("clariden.rte"), "C", Pace.DAV, 0, 1796900000000L,
                false, true, new ArrayList<CoursePoints.Named>());
        assertEquals(0, routeOff.coursePoints.size());
        // Switched off: turns are counted but not included.
        final CourseBuilder.Course off = CourseBuilder.build(item("clariden.rte"), "C", Pace.DAV, 0, 1796900000000L,
                false, new ArrayList<CoursePoints.Named>());
        assertEquals(17, off.turnsFound);
        assertEquals(0, off.coursePoints.size());
    }

    @Test
    public void turnsByAngle() {
        assertEquals(null, CoursePoints.turnType(Double.NaN));
        assertEquals(null, CoursePoints.turnType(20));
        assertEquals(null, CoursePoints.turnType(340));
        assertEquals(Integer.valueOf(CoursePoints.TYPE_SLIGHT_RIGHT), CoursePoints.turnType(45));
        assertEquals(Integer.valueOf(CoursePoints.TYPE_RIGHT), CoursePoints.turnType(90));
        assertEquals(Integer.valueOf(CoursePoints.TYPE_SHARP_RIGHT), CoursePoints.turnType(130));
        assertEquals(Integer.valueOf(CoursePoints.TYPE_U_TURN), CoursePoints.turnType(180));
        assertEquals(Integer.valueOf(CoursePoints.TYPE_SHARP_LEFT), CoursePoints.turnType(230));
        assertEquals(Integer.valueOf(CoursePoints.TYPE_LEFT), CoursePoints.turnType(270));
        assertEquals(Integer.valueOf(CoursePoints.TYPE_SLIGHT_LEFT), CoursePoints.turnType(310));
    }

    @Test
    public void waypointsOnTheRouteBecomeNamedPoints() throws Exception {
        final GpxFile.Item track = item("laliderertal.gpx");
        final GpxFile.Point mid = track.points.get(280);
        final List<CoursePoints.Named> named = Arrays.asList(
                new CoursePoints.Named("Far away", mid.latitude + 0.01, mid.longitude),
                new CoursePoints.Named("Brücke über den Bach", mid.latitude + 0.0002, mid.longitude), // about 22 m off
                new CoursePoints.Named("Start", track.points.get(0).latitude, track.points.get(0).longitude));
        final CourseBuilder.Course c = CourseBuilder.build(track, "L", Pace.DAV, 0, 1796900000000L, true, named);
        assertEquals(Arrays.asList(1, 2), c.onRoute);
        assertEquals(2, c.coursePoints.size());
        // In order along the course, with their names.
        final CourseFile.CoursePoint start = c.coursePoints.get(0);
        final CourseFile.CoursePoint bridge = c.coursePoints.get(1);
        assertEquals("Start", start.name);
        assertEquals(0, start.distanceCm);
        assertEquals("Brücke über den Bach", bridge.name);
        assertTrue(bridge.distanceCm > 300000 && bridge.distanceCm < 600000);
        // Its time lies between the course's start and end.
        assertTrue(bridge.time > c.points.get(0).time && bridge.time < c.points.get(c.points.size() - 1).time);
        // The file holds them; it grows by their messages.
        final byte[] with = c.toFit();
        final byte[] without = CourseBuilder.build(track, "L", Pace.DAV, 0, 1796900000000L).toFit();
        assertTrue(with.length > without.length);
    }

    @Test
    public void pointNames() {
        assertEquals("Hier", CoursePoints.pointName(" Hier "));
        assertEquals("Lauteraarhorn", CoursePoints.pointName("Lauteraarhorn"));
        // Cut at 32 bytes like a course name: "Ö" and "ä" take two each.
        assertEquals("Ödenwinkelkäs über dem Stubac", CoursePoints.pointName("Ödenwinkelkäs über dem Stubachtal"));
    }
}
