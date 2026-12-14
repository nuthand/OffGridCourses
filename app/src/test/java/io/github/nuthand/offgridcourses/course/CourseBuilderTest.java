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

import java.io.InputStream;
import java.util.List;

import io.github.nuthand.offgridcourses.fit.CourseFile;
import io.github.nuthand.offgridcourses.fit.TestCourse;
import io.github.nuthand.offgridcourses.gpx.GpxFile;
import io.github.nuthand.offgridcourses.gpx.GpxParser;
import io.github.nuthand.offgridcourses.protocol.ChecksumCalculator;

/**
 * Real files: AlpineQuest exports and a DAV route. Expected figures come from an independent
 * calculation of the same method (WGS84 distances, 5 m elevation threshold, DIN 33466).
 */
public class CourseBuilderTest {

    static GpxFile load(final String name) throws Exception {
        try (InputStream in = CourseBuilderTest.class.getResourceAsStream("/gpx/" + name)) {
            return GpxParser.parse(in);
        }
    }

    private static void assertNear(final double expected, final double actual, final double tolerance) {
        assertTrue("expected " + expected + " got " + actual, Math.abs(expected - actual) <= tolerance);
    }

    @Test
    public void alpineQuestRouteGivesTheTestCourse() throws Exception {
        final GpxFile gpx = load("lakeside-route.gpx");
        assertEquals(1, gpx.items.size());
        final GpxFile.Item route = gpx.items.get(0);
        assertEquals(GpxFile.Kind.ROUTE, route.kind);
        assertEquals("Test Lakeside", CourseBuilder.courseName(route, "Test_Lakeside.gpx"));

        final CourseBuilder.Course course = CourseBuilder.build(route, "Test Lakeside", Pace.FLAT, 0, 1796900000000L);
        final List<CourseFile.Point> gb = TestCourse.points(0);
        assertEquals(gb.size(), course.points.size());
        for (int i = 0; i < gb.size(); i++) {
            assertEquals(gb.get(i).latitude, course.points.get(i).latitude);
            assertEquals(gb.get(i).longitude, course.points.get(i).longitude);
            assertNear(gb.get(i).distanceCm, course.points.get(i).distanceCm, 1);
        }
        assertEquals(421, course.seconds); // 590 m at 1.4 m/s
        assertTrue(!course.hasElevation);
    }

    @Test
    public void laliderertalTimesAndName() throws Exception {
        final GpxFile gpx = load("laliderertal.gpx");
        final GpxFile.Item track = gpx.items.get(0);
        assertEquals(GpxFile.Kind.TRACK, track.kind);
        assertEquals(560, track.points.size());
        // The metadata name is the club, not the trail; the course takes the track's name.
        assertTrue(gpx.metadataName.startsWith("DAV Sektion Oberland"));
        // Shortened to 32 bytes, as the 945 shows it: "Durch das Laliderertal auf die F".
        assertEquals("Durch das Laliderertal auf die F", CourseBuilder.courseName(track, "t23301152.gpx"));

        final CourseBuilder.Course dav = CourseBuilder.build(track, "x", Pace.DAV, 0, 0);
        assertNear(8975.0, dav.distanceM, 0.5);
        assertNear(850, dav.ascentM, 1);
        assertNear(36, dav.descentM, 1);
        assertNear(14491, dav.seconds, 2);   // 4:01
        assertNear(6411, CourseBuilder.build(track, "x", Pace.FLAT, 0, 0).seconds, 2);   // 1:46
        assertNear(11981, CourseBuilder.build(track, "x", Pace.SAC, 0, 0).seconds, 2);   // 3:19
        assertNear(14491 * 7 / 6.0, CourseBuilder.build(track, "x", Pace.DAV, 10, 0).seconds, 2); // 10 min break per hour
        assertTrue(dav.hasElevation);
    }

    @Test
    public void weissseespitzDropsDuplicatesAndKeepsTimeMoving() throws Exception {
        final GpxFile.Item track = load("weissseespitz.gpx").items.get(0);
        final CourseBuilder.Course dav = CourseBuilder.build(track, "Weissseespitz", Pace.DAV, 0, 1796900000000L);
        assertEquals(388, dav.points.size()); // 390 minus two points on the same spot
        assertNear(12442.0, dav.distanceM, 0.5);
        assertNear(22902, dav.seconds, 2); // 6:21
        for (int i = 1; i < dav.points.size(); i++) {
            assertTrue(dav.points.get(i).time > dav.points.get(i - 1).time);
            assertTrue(dav.points.get(i).distanceCm >= dav.points.get(i - 1).distanceCm);
        }
        // Steep descent is slower than flat walking: the effort spread follows the terrain.
        final byte[] fit = dav.toFit();
        assertEquals(0, ChecksumCalculator.computeCrc(fit, 0, fit.length));
    }

    @Test
    public void waypointFile() throws Exception {
        final GpxFile gpx = load("bench.gpx");
        assertEquals(0, gpx.items.size());
        assertEquals(1, gpx.waypoints.size());
        assertEquals("Bench", gpx.waypoints.get(0).name);
        assertNear(47.0531850, gpx.waypoints.get(0).point.latitude, 1e-9);
        assertNear(436.20, gpx.waypoints.get(0).point.elevation, 1e-9);
    }

    @Test
    public void namesAreShortenedOnCharacterBoundaries() {
        assertEquals("Falkenhütte", CourseBuilder.shorten("Falkenhütte", 12));
        assertEquals("Falkenh", CourseBuilder.shorten("Falkenhütte", 8)); // ü is two bytes, not split
    }

    @Test
    public void unnamedItemTakesFileName() throws Exception {
        final GpxFile gpx = GpxParser.parse(new java.io.ByteArrayInputStream(
                "<gpx version=\"1.0\"><trk><trkseg><trkpt lat=\"1\" lon=\"2\"/><trkpt lat=\"1.001\" lon=\"2\"/></trkseg></trk></gpx>"
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        assertEquals("Morning walk", CourseBuilder.courseName(gpx.items.get(0), "Morning walk.gpx"));
    }
}
