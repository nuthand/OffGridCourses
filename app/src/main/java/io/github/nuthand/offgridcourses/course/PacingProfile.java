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

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * A pacing profile: how fast the user walks, whether climbing counts, and the breaks added per
 * hour. Four standard profiles come with the app; all can be changed, removed and added to.
 * Stored as plain lines in the settings, one profile per line.
 */
public final class PacingProfile {
    public static final String FLAT = "FLAT";
    public static final String DAV = "DAV";
    public static final String SAC = "SAC";
    /** The Pro profile, standard until 0.9.18; only used to update saved profiles. */
    public static final String RETIRED_PRO = "PRO";
    public static final String SKI = "SKI";
    /** The profile made from the earlier Custom pace. */
    public static final String CUSTOM = "CUSTOM";

    public static final double MIN_KMH = 0.5;
    public static final double MAX_KMH = 30;
    public static final int MIN_UP = 50;
    public static final int MAX_UP = 3000;
    public static final int MIN_DOWN = 50;
    public static final int MAX_DOWN = 5000;
    public static final int MAX_BREAKS = 30;

    private static final List<String> STANDARD_IDS = Arrays.asList(FLAT, DAV, SAC, SKI);

    @NonNull public final String id;
    /** The user's name, or null for the app's own name of a standard profile (translated). */
    @Nullable public final String name;
    public final double kmPerHour;
    public final boolean countClimb;
    public final int upPerHour;
    public final int downPerHour;
    /** Minutes added for every hour of walking. */
    public final int breakMinutes;

    public PacingProfile(@NonNull final String id, @Nullable final String name, final double kmPerHour,
                         final boolean countClimb, final int upPerHour, final int downPerHour, final int breakMinutes) {
        this.id = id;
        this.name = name == null || name.trim().isEmpty() ? null : clean(name);
        this.kmPerHour = clamp(kmPerHour, MIN_KMH, MAX_KMH);
        this.countClimb = countClimb;
        this.upPerHour = (int) clamp(upPerHour, MIN_UP, MAX_UP);
        this.downPerHour = (int) clamp(downPerHour, MIN_DOWN, MAX_DOWN);
        this.breakMinutes = (int) clamp(breakMinutes, 0, MAX_BREAKS);
    }

    /**
     * The standard profiles, as the README describes them. Flat ignores elevation; the others use
     * the DIN 33466 method with the hourly figures of the Bergfreunde walking-time calculator.
     */
    @NonNull
    public static List<PacingProfile> standard(final int breakMinutes) {
        return Arrays.asList(
                new PacingProfile(FLAT, null, 5, false, 300, 500, breakMinutes),
                new PacingProfile(DAV, null, 4, true, 300, 500, breakMinutes),
                new PacingProfile(SAC, null, 4, true, 400, 800, breakMinutes),
                new PacingProfile(SKI, null, 4, true, 300, 1200, breakMinutes));
    }

    /**
     * Saved profiles brought up to date. The Pro profile is no longer standard: dropped when it
     * is as it came with the app (breaks aside), otherwise kept as the user's own under [proName],
     * with the same id, so a route that uses it keeps it.
     *
     * @return the same list when there was nothing to update
     */
    @NonNull
    public static List<PacingProfile> withoutRetired(@NonNull final List<PacingProfile> current,
                                                     @NonNull final String proName) {
        final List<PacingProfile> result = new ArrayList<>();
        boolean changed = false;
        for (final PacingProfile p : current) {
            if (!p.id.equals(RETIRED_PRO) || p.name != null) {
                result.add(p);
            } else if (p.countClimb && p.kmPerHour == 6 && p.upPerHour == 600 && p.downPerHour == 1000) {
                changed = true;
            } else {
                result.add(new PacingProfile(p.id, proName, p.kmPerHour, p.countClimb, p.upPerHour,
                        p.downPerHour, p.breakMinutes));
                changed = true;
            }
        }
        return changed && !result.isEmpty() ? result : current;
    }

    public static boolean isStandard(@NonNull final String id) {
        return STANDARD_IDS.contains(id);
    }

    /** The pace to convert courses with; breaks are added separately. */
    @NonNull
    public Pace toPace() {
        return countClimb ? new Pace(id, upPerHour, downPerHour, kmPerHour) : Pace.level(id, kmPerHour);
    }

    /** Walking time with breaks, in seconds. */
    public double seconds(final double distanceM, final double ascentM, final double descentM) {
        return toPace().seconds(distanceM, ascentM, descentM) * (1.0 + breakMinutes / 60.0);
    }

    /**
     * The standard profiles back as they came with the app, in their places, missing ones added
     * at their place in the standard order; the user's own profiles stay after them.
     */
    @NonNull
    public static List<PacingProfile> resetStandard(@NonNull final List<PacingProfile> current) {
        final List<PacingProfile> result = new ArrayList<>(standard(0));
        for (final PacingProfile p : current) {
            if (!isStandard(p.id)) {
                result.add(p);
            }
        }
        return result;
    }

    /** A new id for a profile the user adds, not used in the list yet. */
    @NonNull
    public static String newId(@NonNull final List<PacingProfile> current) {
        int n = current.size() + 1;
        while (true) {
            final String id = "P" + n;
            boolean used = false;
            for (final PacingProfile p : current) {
                if (p.id.equals(id)) {
                    used = true;
                    break;
                }
            }
            if (!used) {
                return id;
            }
            n++;
        }
    }

    // ---- storage ----

    /** One line per profile: id, name, km/h, climbing, up, down, breaks, separated by tabs. */
    @NonNull
    public static String encode(@NonNull final List<PacingProfile> profiles) {
        final StringBuilder sb = new StringBuilder();
        for (final PacingProfile p : profiles) {
            sb.append(p.id).append('\t')
                    .append(p.name == null ? "" : p.name).append('\t')
                    .append(String.format(Locale.ROOT, "%.2f", p.kmPerHour)).append('\t')
                    .append(p.countClimb ? '1' : '0').append('\t')
                    .append(p.upPerHour).append('\t')
                    .append(p.downPerHour).append('\t')
                    .append(p.breakMinutes).append('\n');
        }
        return sb.toString();
    }

    /** The profiles from {@link #encode}; lines that cannot be read are left out. */
    @NonNull
    public static List<PacingProfile> decode(@Nullable final String text) {
        if (text == null || text.isEmpty()) {
            return Collections.emptyList();
        }
        final List<PacingProfile> result = new ArrayList<>();
        for (final String line : text.split("\n")) {
            final String[] f = line.split("\t", -1);
            if (f.length < 7 || f[0].isEmpty()) {
                continue;
            }
            try {
                result.add(new PacingProfile(f[0], f[1], Double.parseDouble(f[2]), "1".equals(f[3]),
                        Integer.parseInt(f[4]), Integer.parseInt(f[5]), Integer.parseInt(f[6])));
            } catch (final NumberFormatException e) {
                // Left out.
            }
        }
        return result;
    }

    private static String clean(final String name) {
        return name.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim();
    }

    private static double clamp(final double v, final double min, final double max) {
        return Math.max(min, Math.min(max, v));
    }
}
