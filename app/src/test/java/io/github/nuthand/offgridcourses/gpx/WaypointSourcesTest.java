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

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.List;

import io.github.nuthand.offgridcourses.course.Coordinates;
import io.github.nuthand.offgridcourses.fit.LocationFile;

/** Waypoints from AlpineQuest sets, geo: links and typed coordinates, and the file for the watch. */
public class WaypointSourcesTest {

    // ---- AlpineQuest set ----

    @Test
    public void alpineQuestSetHasNamesAndHeights() throws Exception {
        final RouteFiles.Result r = RouteFiles.read(RouteFilesTest.bytes("einde-pad.set"), "Einde pad.set");
        assertEquals(RouteFiles.Format.ALPINEQUEST_SET, r.format);
        assertEquals(0, r.file.items.size());
        assertEquals("Einde pad", r.file.metadataName);
        final List<GpxFile.Waypoint> w = r.file.waypoints;
        assertEquals(3, w.size());
        assertEquals("Hier", w.get(0).name);
        assertEquals("P6", w.get(1).name);
        assertEquals("P4", w.get(2).name);
        assertEquals(47.4301332, w.get(0).point.latitude, 1e-9);
        assertEquals(11.5355208, w.get(0).point.longitude, 1e-9);
        assertEquals(1193.312, w.get(0).point.elevation, 1e-6);
        assertEquals(1073.043, w.get(1).point.elevation, 1e-6);
        assertEquals(1004.581, w.get(2).point.elevation, 1e-6);
        // Recognised from its first bytes when the name has no extension.
        assertEquals(RouteFiles.Format.ALPINEQUEST_SET, RouteFiles.read(RouteFilesTest.bytes("einde-pad.set"), "shared").format);
    }

    @Test
    public void damagedSetIsReportedNotGuessed() throws Exception {
        final byte[] good = RouteFilesTest.bytes("einde-pad.set");
        final RouteFiles.Problem cut = problem(Arrays.copyOf(good, good.length - 3));
        assertEquals(RouteFiles.Problem.ALPINEQUEST_LAYOUT, cut);
        final byte[] badType = good.clone();
        ByteBuffer.wrap(badType).putInt(0x48, -7); // the "dte" entry gets an unknown type
        assertEquals(RouteFiles.Problem.ALPINEQUEST_LAYOUT, problem(badType));
        final byte[] unknownKind = good.clone();
        unknownKind[2] = 0x0a;
        assertEquals(RouteFiles.Problem.ALPINEQUEST_OTHER, problem(unknownKind));
    }

    private static RouteFiles.Problem problem(final byte[] data) {
        try {
            RouteFiles.read(data, "x");
        } catch (final RouteFiles.ReadException e) {
            return e.problem;
        }
        return null;
    }

    @Test
    public void routeStillMatchesItsGpxExport() throws Exception {
        final GpxFile rte = RouteFiles.read(RouteFilesTest.bytes("clariden.rte"), "Clariden dag 2.rte").file;
        assertEquals("Clariden dag 2", rte.items.get(0).name);
        assertEquals(55, rte.items.get(0).points.size());
        assertTrue(!rte.items.get(0).hasElevation());
    }

    // ---- geo: links ----

    @Test
    public void geoLinks() {
        GpxFile.Waypoint w = GeoUri.parse("geo:39.781306,2.89846?q=39.781306,2.89846(Ext.+1)");
        assertEquals(39.781306, w.point.latitude, 1e-9);
        assertEquals(2.89846, w.point.longitude, 1e-9);
        assertEquals("Ext. 1", w.name);

        w = GeoUri.parse("geo:0,0?q=47.5,11.25(H%C3%BCtte)");
        assertEquals(47.5, w.point.latitude, 1e-9);
        assertEquals("Hütte", w.name);

        w = GeoUri.parse("geo:46.5,7.9,2100;u=10");
        assertEquals(2100, w.point.elevation, 1e-9);
        assertEquals(null, w.name);

        w = GeoUri.parse("GEO:-33.9,18.4?z=12");
        assertEquals(-33.9, w.point.latitude, 1e-9);

        // AlpineQuest's "Open with" link, from the log: the position text stands where the name goes.
        w = GeoUri.parse("geo:0,0?q=36.9134167,-4.7525556(36%C2%B054%E2%80%B248.30%E2%80%B3%E2%80%AFN+04%C2%B045%E2%80%B209.20%E2%80%B3%E2%80%AFW)&z=12");
        assertEquals(36.9134167, w.point.latitude, 1e-9);
        assertEquals(-4.7525556, w.point.longitude, 1e-9);
        assertEquals(null, w.name);

        assertEquals(null, GeoUri.parse("geo:0,0?q=Some+street"));
        assertEquals(null, GeoUri.parse("geo:95,10"));
        assertEquals(null, GeoUri.parse("https://example.com"));
        assertEquals(null, GeoUri.parse(null));
    }

    @Test
    public void pastedShareText() {
        // AlpineQuest's Share text, copied: the name is only in the sentence.
        GpxFile.Waypoint w = GeoUri.fromText("De locatie van \"Ext. 1\" is geo:39.781306,2.89846 https://geo.ldks.net/39.781306,2.89846,12(Ext.+1)");
        assertEquals("Ext. 1", w.name);
        assertEquals(39.781306, w.point.latitude, 1e-9);
        assertEquals(2.89846, w.point.longitude, 1e-9);
        w = GeoUri.fromText("The location of “Hut” is geo:46.5,7.9");
        assertEquals("Hut", w.name);
        w = GeoUri.fromText("geo:46.5,7.9?q=46.5,7.9(Gipfel)");
        assertEquals("Gipfel", w.name);
        w = GeoUri.fromText("Here: geo:46.5,7.9");
        assertEquals(null, w.name);
        assertEquals(null, GeoUri.fromText("47.7, 12.0"));
        assertEquals(null, GeoUri.fromText(null));
    }

    // ---- Typed coordinates ----

    private static void assertAt(final Coordinates.LatLon p, final double lat, final double lon, final double tolerance) {
        assertTrue("no position", p != null);
        assertEquals(lat, p.latitude, tolerance);
        assertEquals(lon, p.longitude, tolerance);
    }

    @Test
    public void degrees() {
        assertAt(Coordinates.parseDegrees("47.71778, 12.03556"), 47.71778, 12.03556, 1e-9);
        assertAt(Coordinates.parseDegrees("47.71778 12.03556"), 47.71778, 12.03556, 1e-9);
        assertAt(Coordinates.parseDegrees("47,71778 12,03556"), 47.71778, 12.03556, 1e-9);
        assertAt(Coordinates.parseDegrees("N 47.71778 E 12.03556"), 47.71778, 12.03556, 1e-9);
        assertAt(Coordinates.parseDegrees("47.71778N 12.03556E"), 47.71778, 12.03556, 1e-9);
        assertAt(Coordinates.parseDegrees("E 12.03556 N 47.71778"), 47.71778, 12.03556, 1e-9);
        assertAt(Coordinates.parseDegrees("-33.9, 18.4"), -33.9, 18.4, 1e-9);
        assertAt(Coordinates.parseDegrees("33.9 S 70.5 W"), -33.9, -70.5, 1e-9);
        // As AlpineQuest shows it.
        assertAt(Coordinates.parseDegrees("47°43'04.00\" N 12°02'08.00\" E"), 47.717778, 12.035556, 1e-6);
        assertAt(Coordinates.parseDegrees("47°43′04″N, 12°02′08″E"), 47.717778, 12.035556, 1e-6);
        assertAt(Coordinates.parseDegrees("N 47° 43.067' E 12° 2.133'"), 47.717783, 12.03555, 1e-6);
        assertAt(Coordinates.parseDegrees("47°43'04,5\" N 12°02'08\" O", Coordinates.LetterO.EAST), 47.717917, 12.035556, 1e-6);

        assertEquals(null, Coordinates.parseDegrees(""));
        assertEquals(null, Coordinates.parseDegrees("47.7"));
        assertEquals(null, Coordinates.parseDegrees("47.7 12.0 5.0"));
        assertEquals(null, Coordinates.parseDegrees("Hut 47.7 12.0"));
        assertEquals(null, Coordinates.parseDegrees("95.0 12.0"));
        assertEquals(null, Coordinates.parseDegrees("N 47.7 N 12.0"));
        assertEquals(null, Coordinates.parseDegrees("47°75' N 12° E"));
    }

    @Test
    public void letterOFollowsTheLanguage() {
        // Bilbao: O is Oeste, west.
        assertAt(Coordinates.parseDegrees("43.26 N 2.93 O", Coordinates.letterO(java.util.Locale.forLanguageTag("es-ES"))), 43.26, -2.93, 1e-9);
        assertAt(Coordinates.parseDegrees("48°23'24\" N 4°29'24\" O", Coordinates.letterO(java.util.Locale.FRANCE)), 48.39, -4.49, 1e-6);
        assertAt(Coordinates.parseDegrees("N 47.7 O 12.0", Coordinates.letterO(java.util.Locale.GERMANY)), 47.7, 12.0, 1e-9);
        assertAt(Coordinates.parseDegrees("N 52.1 O 5.2", Coordinates.letterO(java.util.Locale.forLanguageTag("nl"))), 52.1, 5.2, 1e-9);
        // English does not say: no position rather than a wrong one. E and W work in every language.
        assertEquals(null, Coordinates.parseDegrees("43.26 N 2.93 O", Coordinates.letterO(java.util.Locale.ENGLISH)));
        assertAt(Coordinates.parseDegrees("43.26 N 2.93 W", Coordinates.LetterO.UNKNOWN), 43.26, -2.93, 1e-9);
        assertAt(Coordinates.parseDegrees("43.26 N 2.93 E", Coordinates.LetterO.WEST), 43.26, 2.93, 1e-9);
    }

    @Test
    public void minusSignsWithMinutesAndSeconds() {
        assertAt(Coordinates.parseDegrees("-33°51'25\", 151°12'0\""), -33.856944, 151.2, 1e-6);
        assertAt(Coordinates.parseDegrees("-0°30' -70°15'"), -0.5, -70.25, 1e-9);
        assertAt(Coordinates.parseDegrees("\u221233.9, 18.4"), -33.9, 18.4, 1e-9);
        // A dash between the two is not a minus sign.
        assertEquals(null, Coordinates.parseDegrees("47°43'-12°02'"));
        assertEquals(null, Coordinates.parseDegrees("47°43' - 12°02'"));
    }

    @Test
    public void swissGrid() {
        // swisstopo's reference points.
        assertAt(Coordinates.parseSwiss("2 600 000 / 1 200 000"), 46.951081, 7.438637, 1e-6);
        assertAt(Coordinates.parseSwiss("2'700'000 1'100'000"), 46.044127, 8.730499, 1e-6);
        assertAt(Coordinates.parseSwiss("600000, 200000"), 46.951081, 7.438637, 1e-6);
        assertAt(Coordinates.parseSwiss("N 1200000 E 2600000"), 46.951081, 7.438637, 1e-6);
        // AlpineQuest's own display, outside Switzerland: within about 20 m of its 47°43'04" N 12°02'08" E.
        assertAt(Coordinates.parseSwiss("Y = 944753  X = 295346"), 47.717778, 12.035556, 3e-4);

        assertEquals(null, Coordinates.parseSwiss("2600000"));
        assertEquals(null, Coordinates.parseSwiss("2600000 200000"));
        assertEquals(null, Coordinates.parseSwiss("Hut 600000 200000"));
    }

    // ---- The file for the watch ----

    @Test
    public void locationFile() {
        final byte[] one = LocationFile.build(
                java.util.Collections.singletonList(new LocationFile.Waypoint("Lakeside", 47.0531850, 8.3109570, Double.NaN)),
                "Gadgetbridge", 1796900000000L, 1);
        // Header 14, file_id 27 + 29, creator 9 + 3, location 21 + 24, CRC 2.
        assertEquals(129, one.length);
        assertEquals('.', one[8]);
        assertEquals('F', one[9]);
        final byte[] three = LocationFile.build(Arrays.asList(
                new LocationFile.Waypoint("Hier", 47.43, 11.53, 1193.3),
                new LocationFile.Waypoint("P6", 47.44, 11.54, Double.NaN),
                new LocationFile.Waypoint("P4", 47.45, 11.55, 1004.6)), "OffGrid Courses", 1796900000000L, 1);
        assertTrue(three.length > one.length);
    }
}
