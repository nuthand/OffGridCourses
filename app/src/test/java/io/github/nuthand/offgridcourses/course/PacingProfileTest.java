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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Pacing profiles: times, storage, reset and the limits. */
public class PacingProfileTest {

    private static PacingProfile byId(final List<PacingProfile> list, final String id) {
        for (final PacingProfile p : list) {
            if (p.id.equals(id)) {
                return p;
            }
        }
        throw new AssertionError("no " + id);
    }

    @Test
    public void standardProfilesGiveTheEarlierPresetTimes() {
        final List<PacingProfile> standard = PacingProfile.standard(0);
        // Same figures as the earlier presets: same time for a 12.44 km route with 1,234 m up and down.
        for (final Pace old : new Pace[]{Pace.DAV, Pace.SAC, Pace.SKI}) {
            final double expected = old.seconds(12440, 1234, 1234);
            assertEquals(old.id, expected, byId(standard, old.id).seconds(12440, 1234, 1234), 0.001);
        }
        // Flat: 5 km/h, elevation ignored, so 10 km take 2 hours whatever the climb.
        assertEquals(7200, byId(standard, PacingProfile.FLAT).seconds(10000, 1000, 1000), 0.001);
        assertTrue(byId(standard, PacingProfile.FLAT).toPace().isFlat());
    }

    @Test
    public void exampleOfTheMockupWithBreaks() {
        // 10 km with 1,000 m up at 4 km/h, 300 m/h up, 10 min/h breaks: 5:21 h; without climbing 2:55 h.
        final PacingProfile ski = new PacingProfile("SKI", null, 4, true, 300, 1200, 10);
        assertEquals(5 * 3600 + 21 * 60, Math.round(ski.seconds(10000, 1000, 0) / 60) * 60);
        final PacingProfile level = new PacingProfile("SKI", null, 4, false, 300, 1200, 10);
        assertEquals(2 * 3600 + 55 * 60, Math.round(level.seconds(10000, 1000, 0) / 60) * 60);
    }

    @Test
    public void aSpeedTypedInMilesSurvivesARestart() {
        final double kmh = 2.5 * 1.609344;
        final List<PacingProfile> back = PacingProfile.decode(PacingProfile.encode(
                Collections.singletonList(new PacingProfile("P1", "Miles", kmh, false, 300, 500, 0))));
        // 10 km takes the same time before and after, to the second.
        assertEquals(10 / kmh * 3600, back.get(0).seconds(10_000, 0, 0), 0.1);
    }

    @Test
    public void encodeAndDecodeKeepEverything() {
        final List<PacingProfile> list = new ArrayList<>(PacingProfile.standard(5));
        list.add(new PacingProfile("P7", "Trail\trunning", 9.5, true, 700, 1200, 0));
        final List<PacingProfile> back = PacingProfile.decode(PacingProfile.encode(list));
        assertEquals(list.size(), back.size());
        for (int i = 0; i < list.size(); i++) {
            final PacingProfile a = list.get(i);
            final PacingProfile b = back.get(i);
            assertEquals(a.id, b.id);
            assertEquals(a.name, b.name);
            assertEquals(a.kmPerHour, b.kmPerHour, 0.001);
            assertEquals(a.countClimb, b.countClimb);
            assertEquals(a.upPerHour, b.upPerHour);
            assertEquals(a.downPerHour, b.downPerHour);
            assertEquals(a.breakMinutes, b.breakMinutes);
        }
        // A tab in a name would break the line; it becomes a space.
        assertEquals("Trail running", back.get(4).name);
        assertNull(back.get(0).name);
    }

    @Test
    public void unreadableLinesAreLeftOut() {
        final List<PacingProfile> back = PacingProfile.decode("FLAT\t\t5.00\t0\t300\t500\t0\nbroken\nX\t\tnope\t1\t1\t1\t1\n");
        assertEquals(1, back.size());
        assertEquals(0, PacingProfile.decode(null).size());
    }

    @Test
    public void resetRestoresStandardAndKeepsOwnProfiles() {
        final List<PacingProfile> current = Arrays.asList(
                new PacingProfile(PacingProfile.DAV, "Slow DAV", 3, true, 250, 400, 10),
                new PacingProfile("P2", "Trail running", 9, true, 700, 1200, 0));
        final List<PacingProfile> reset = PacingProfile.resetStandard(current);
        assertEquals(5, reset.size());
        assertEquals(PacingProfile.FLAT, reset.get(0).id);
        final PacingProfile dav = byId(reset, PacingProfile.DAV);
        assertNull(dav.name);
        assertEquals(300, dav.upPerHour);
        assertEquals(0, dav.breakMinutes);
        assertEquals("P2", reset.get(4).id);
    }

    @Test
    public void limitsAndNewIds() {
        final PacingProfile wild = new PacingProfile("P1", "  ", 99, true, 1, 99999, 120);
        assertNull(wild.name);
        assertEquals(PacingProfile.MAX_KMH, wild.kmPerHour, 0);
        assertEquals(PacingProfile.MIN_UP, wild.upPerHour);
        assertEquals(PacingProfile.MAX_DOWN, wild.downPerHour);
        assertEquals(PacingProfile.MAX_BREAKS, wild.breakMinutes);
        final List<PacingProfile> list = new ArrayList<>(PacingProfile.standard(0));
        list.add(new PacingProfile("P6", "x", 4, false, 300, 500, 0));
        assertEquals("P7", PacingProfile.newId(list));
        assertFalse(PacingProfile.isStandard("P7"));
    }

    @Test
    public void retiredProIsDroppedOrKeptAsOwn() {
        final List<PacingProfile> saved = new java.util.ArrayList<>(PacingProfile.standard(5));
        saved.add(3, new PacingProfile(PacingProfile.RETIRED_PRO, null, 6, true, 600, 1000, 5));
        // Unchanged (breaks aside): dropped.
        final List<PacingProfile> dropped = PacingProfile.withoutRetired(saved, "Pro");
        assertEquals(4, dropped.size());
        for (final PacingProfile p : dropped) {
            assertTrue(p.id, !p.id.equals(PacingProfile.RETIRED_PRO));
        }
        // Changed: kept in its place, as the user's own, same id.
        saved.set(3, new PacingProfile(PacingProfile.RETIRED_PRO, null, 7, true, 700, 1100, 0));
        final List<PacingProfile> kept = PacingProfile.withoutRetired(saved, "Profi");
        assertEquals(5, kept.size());
        assertEquals("Profi", kept.get(3).name);
        assertEquals(700, kept.get(3).upPerHour);
        assertTrue(!PacingProfile.isStandard(kept.get(3).id));
        // Nothing to update: the same list back.
        assertTrue(PacingProfile.withoutRetired(dropped, "Pro") == dropped);
    }
}
