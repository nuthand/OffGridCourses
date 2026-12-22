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
package io.github.nuthand.offgridcourses.gpx;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import io.github.nuthand.offgridcourses.course.CourseBuilder;
import io.github.nuthand.offgridcourses.course.RouteShape;

/** The file formats from Swiss Maps and AlpineQuest, recognised by content. */
public class RouteFilesTest {

    public static byte[] bytes(final String name) throws Exception {
        try (InputStream in = RouteFilesTest.class.getResourceAsStream("/gpx/" + name)) {
            final ByteArrayOutputStream out = new ByteArrayOutputStream();
            final byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        }
    }

    private static RouteFiles.Problem problem(final byte[] data, final String name) {
        try {
            RouteFiles.read(data, name);
        } catch (final RouteFiles.ReadException e) {
            return e.problem;
        }
        return null;
    }

    private static void assertSamePoints(final List<GpxFile.Point> a, final List<GpxFile.Point> b) {
        assertEquals(a.size(), b.size());
        for (int i = 0; i < a.size(); i++) {
            assertEquals(a.get(i).latitude, b.get(i).latitude, 1e-9);
            assertEquals(a.get(i).longitude, b.get(i).longitude, 1e-9);
        }
    }

    // ---- AlpineQuest ----

    @Test
    public void alpineQuestRouteMatchesItsGpxExport() throws Exception {
        final RouteFiles.Result rte = RouteFiles.read(bytes("clariden.rte"), "Clariden dag 2.rte");
        assertEquals(RouteFiles.Format.ALPINEQUEST_ROUTE, rte.format);
        assertEquals(1, rte.file.items.size());
        final GpxFile.Item route = rte.file.items.get(0);
        assertEquals(GpxFile.Kind.ROUTE, route.kind);
        assertEquals("Clariden dag 2", route.name);
        final GpxFile gpx = RouteFiles.read(bytes("clariden.gpx"), "Clariden dag 2.gpx").file;
        assertSamePoints(gpx.items.get(0).points, route.points);
        assertEquals(55, route.points.size());
        // Also without a file name, as some apps share.
        assertEquals(RouteFiles.Format.ALPINEQUEST_ROUTE, RouteFiles.read(bytes("clariden.rte"), null).format);
    }

    @Test
    public void changedAlpineQuestLayoutIsReportedNotGuessed() throws Exception {
        final byte[] good = bytes("clariden.rte");
        // Cut short.
        assertEquals(RouteFiles.Problem.ALPINEQUEST_LAYOUT, problem(Arrays.copyOf(good, good.length - 10), "a.rte"));
        // Extra data at the end.
        assertEquals(RouteFiles.Problem.ALPINEQUEST_LAYOUT, problem(Arrays.copyOf(good, good.length + 24), "a.rte"));
        // Point count no longer matches the header.
        final byte[] count = good.clone();
        ByteBuffer.wrap(count).putInt(0xe8, 54);
        assertEquals(RouteFiles.Problem.ALPINEQUEST_LAYOUT, problem(count, "a.rte"));
        // First point no longer matches the header.
        final byte[] moved = good.clone();
        moved[0xff] ^= 1;
        assertEquals(RouteFiles.Problem.ALPINEQUEST_LAYOUT, problem(moved, "a.rte"));
        // Header size pointing past the end.
        final byte[] header = good.clone();
        ByteBuffer.wrap(header).putInt(4, 100000);
        assertEquals(RouteFiles.Problem.ALPINEQUEST_LAYOUT, problem(header, "a.rte"));
    }

    @Test
    public void otherAlpineQuestFilesAskForGpxExport() throws Exception {
        assertEquals(RouteFiles.Problem.ALPINEQUEST_OTHER, problem(bytes("clariden.rte"), "Recorded.trk"));
        assertEquals(RouteFiles.Problem.ALPINEQUEST_OTHER, problem(bytes("clariden.rte"), "Hut.wpt"));
    }

    // ---- KML and KMZ ----

    @Test
    public void swissMapsKmlMatchesItsGpx() throws Exception {
        final RouteFiles.Result kml = RouteFiles.read(bytes("swiss-berner-oberland.kml"), "map.geo.admin.ch_KML.kml");
        assertEquals(RouteFiles.Format.KML, kml.format);
        final GpxFile gpx = RouteFiles.read(bytes("swiss-two-tracks.gpx"), "x.gpx").file;
        assertEquals(2, kml.file.items.size());
        for (int i = 0; i < 2; i++) {
            final GpxFile.Item item = kml.file.items.get(i);
            // The document name "Berner Oberland" is deliberately not used.
            assertEquals(null, item.name);
            assertTrue(!item.hasElevation());
            assertSamePoints(gpx.items.get(i).points, item.points);
        }
        assertEquals(9, kml.file.items.get(0).points.size());
        assertEquals(6, kml.file.items.get(1).points.size());
    }

    @Test
    public void kmzIsUnzipped() throws Exception {
        final ByteArrayOutputStream zipped = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(zipped)) {
            zip.putNextEntry(new ZipEntry("images/readme.txt"));
            zip.write("not this".getBytes(StandardCharsets.UTF_8));
            zip.putNextEntry(new ZipEntry("doc.kml"));
            zip.write(bytes("swiss-berner-oberland.kml"));
        }
        final RouteFiles.Result kmz = RouteFiles.read(zipped.toByteArray(), "export.kmz");
        assertEquals(RouteFiles.Format.KMZ, kmz.format);
        assertEquals(2, kmz.file.items.size());
    }

    @Test
    public void kmlPlacemarksOfEveryKind() throws Exception {
        final String kml = "<?xml version=\"1.0\"?>"
                + "<kml xmlns=\"http://www.opengis.net/kml/2.2\" xmlns:gx=\"http://www.google.com/kml/ext/2.2\"><Document>"
                + "<name>Ignored</name><Folder><name>Also ignored</name>"
                + "<Placemark><name>Hut</name><Point><coordinates>8.1,46.5,2400</coordinates></Point></Placemark>"
                + "<Placemark><name>Two legs</name><MultiGeometry>"
                + "<LineString><coordinates>8.0,46.0,0 8.1,46.1,0</coordinates></LineString>"
                + "<LineString><coordinates>8.2,46.2,0\n\t 8.3,46.3,0</coordinates></LineString>"
                + "</MultiGeometry></Placemark>"
                + "<Placemark><name>Recorded</name><gx:Track><when>2026-01-01T00:00:00Z</when>"
                + "<gx:coord>8.0 46.0 1000</gx:coord><gx:coord>8.01 46.01 1050.5</gx:coord></gx:Track></Placemark>"
                + "<Placemark><name>Lake</name><Polygon><outerBoundaryIs><LinearRing>"
                + "<coordinates>8,46 8.1,46 8.1,46.1 8,46</coordinates></LinearRing></outerBoundaryIs></Polygon></Placemark>"
                + "</Folder></Document></kml>";
        final GpxFile f = RouteFiles.read(kml.getBytes(StandardCharsets.UTF_8), "x.kml").file;
        assertEquals(2, f.items.size());
        final GpxFile.Item legs = f.items.get(0);
        assertEquals("Two legs", legs.name);
        assertEquals(4, legs.points.size());
        assertEquals(2, legs.segments);
        assertTrue(!legs.hasElevation()); // all zero: no elevation
        final GpxFile.Item recorded = f.items.get(1);
        assertEquals("Recorded", recorded.name);
        assertEquals(1050.5, recorded.points.get(1).elevation, 1e-9);
        assertEquals(1, f.waypoints.size());
        assertEquals("Hut", f.waypoints.get(0).name);
        assertEquals(2400, f.waypoints.get(0).point.elevation, 1e-9);
    }

    // ---- Anything else ----

    @Test
    public void otherFilesAreNotReadable() throws Exception {
        assertEquals(RouteFiles.Problem.NOT_READABLE, problem("Just some text".getBytes(StandardCharsets.UTF_8), "notes.txt"));
        assertEquals(RouteFiles.Problem.NOT_READABLE, problem("<html><body/></html>".getBytes(StandardCharsets.UTF_8), "page.gpx"));
        assertEquals(RouteFiles.Problem.NOT_READABLE, problem(new byte[]{(byte) 0x89, 'P', 'N', 'G', 0, 0}, "photo.png"));
        assertEquals(RouteFiles.Problem.NOT_READABLE, problem(new byte[]{'P', 'K', 3, 4, 0, 0, 0}, "broken.kmz"));
        assertEquals(RouteFiles.Problem.NOT_READABLE, problem(new byte[0], "empty.gpx"));
        // A GPX is still a GPX, whatever its name.
        assertEquals(RouteFiles.Format.GPX, RouteFiles.read(bytes("swiss-two-routes.gpx"), "download.bin").format);
    }

    // ---- Names and preview ----

    @Test
    public void unnamedItemsAreNumberedFromTheFileName() throws Exception {
        final String fileName = "map.geo.admin.ch_GPX_2026-12-13T11_54_32.gpx";
        final GpxFile f = RouteFiles.read(bytes("swiss-two-tracks.gpx"), fileName).file;
        final List<String> names = CourseBuilder.defaultNames(f.items, fileName);
        assertEquals("map.geo.admin.ch_GPX_2026-12-1 1", names.get(0));
        assertEquals("map.geo.admin.ch_GPX_2026-12-1 2", names.get(1));
        for (final String n : names) {
            assertTrue(n.getBytes(StandardCharsets.UTF_8).length <= CourseBuilder.MAX_NAME_BYTES);
        }
        // A single unnamed item gets the plain file name; named items keep their own.
        final GpxFile one = RouteFiles.read(bytes("clariden.rte"), "Clariden dag 2.rte").file;
        assertEquals("Clariden dag 2", CourseBuilder.defaultNames(one.items, "whatever.rte").get(0));
        final GpxFile single = RouteFiles.read(bytes("lakeside-route.gpx"), "x.gpx").file;
        assertEquals(1, CourseBuilder.defaultNames(single.items, "x.gpx").size());
    }

    @Test
    public void numbersAboveNineStillFit() {
        final java.util.ArrayList<GpxFile.Item> items = new java.util.ArrayList<>();
        for (int i = 0; i < 12; i++) {
            items.add(new GpxFile.Item(GpxFile.Kind.TRACK, null,
                    java.util.Collections.singletonList(new GpxFile.Point(46, 8, Double.NaN)), 1));
        }
        items.add(new GpxFile.Item(GpxFile.Kind.TRACK, "Named one",
                java.util.Collections.singletonList(new GpxFile.Point(46, 8, Double.NaN)), 1));
        final List<String> names = CourseBuilder.defaultNames(items, "A very long file name exported from somewhere.gpx");
        assertEquals("A very long file name exporte 1", names.get(0));
        assertEquals("A very long file name exporte 12", names.get(11));
        assertEquals("Named one", names.get(12));
        for (final String n : names) {
            assertTrue(n.getBytes(StandardCharsets.UTF_8).length <= 32);
        }
    }

    @Test
    public void aFileThatIsFarTooLargeIsNotReadWhole() throws Exception {
        final long[] read = {0};
        final java.io.InputStream endless = new java.io.InputStream() {
            @Override public int read() {
                read[0]++;
                return 0;
            }

            @Override public int read(final byte[] b, final int off, final int len) {
                read[0] += len;
                return len;
            }
        };
        try {
            RouteFiles.readAll(endless);
            throw new AssertionError("no limit");
        } catch (final RouteFiles.ReadException e) {
            assertEquals(RouteFiles.Problem.TOO_LARGE, e.problem);
        }
        assertTrue(read[0] < RouteFiles.MAX_FILE_BYTES + 100_000L);
        final byte[] small = bytes("bench.gpx");
        assertEquals(small.length, RouteFiles.readAll(new java.io.ByteArrayInputStream(small)).length);
    }

    @Test
    public void aKmlPointAtAltitudeZeroHasNoHeight() throws Exception {
        final String kml = "<kml><Placemark><name>A</name><Point><coordinates>8,46,0</coordinates></Point></Placemark>"
                + "<Placemark><name>B</name><Point><coordinates>8,46,1200</coordinates></Point></Placemark></kml>";
        final GpxFile f = RouteFiles.read(kml.getBytes(StandardCharsets.UTF_8), "x.kml").file;
        assertTrue(Double.isNaN(f.waypoints.get(0).point.elevation));
        assertEquals(1200, f.waypoints.get(1).point.elevation, 0);
    }

    @Test
    public void allItemsShareOneProjection() throws Exception {
        final GpxFile f = RouteFiles.read(bytes("swiss-two-tracks.gpx"), "x.gpx").file;
        final double[] c = RouteShape.centre(f.items);
        final RouteShape a = RouteShape.of(f.items.get(0).points, 600, 300, c[0], c[1]);
        final RouteShape b = RouteShape.of(f.items.get(1).points, 600, 300, c[0], c[1]);
        assertEquals(a.x(46.6, 8.1), b.x(46.6, 8.1), 0f);
        assertEquals(a.y(46.6, 8.1), b.y(46.6, 8.1), 0f);
        // Together they are centred.
        assertEquals(0, Math.min(a.minX, b.minX) + Math.max(a.maxX, b.maxX), 0.5f);
        assertEquals(0, Math.min(a.minY, b.minY) + Math.max(a.maxY, b.maxY), 0.5f);
    }
}
