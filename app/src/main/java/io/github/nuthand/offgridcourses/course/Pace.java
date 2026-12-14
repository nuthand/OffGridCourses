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

/**
 * Walking pace. FLAT is Gadgetbridge's fixed 1.4 m/s. The others use the DIN 33466 method with the
 * hourly figures from the Bergfreunde walking-time calculator: horizontal and vertical times are
 * worked out separately, and half the smaller is added to the larger. Breaks are not included.
 */
public final class Pace {
    public static final double FLAT_SPEED_MS = 1.4;

    public static final Pace FLAT = new Pace("FLAT", 0, 0, 0);
    public static final Pace DAV = new Pace("DAV", 300, 500, 4);
    public static final Pace SAC = new Pace("SAC", 400, 800, 4);
    public static final Pace PRO = new Pace("PRO", 600, 1000, 6);
    public static final Pace SKI = new Pace("SKI", 300, 1200, 4);

    public static final Pace[] PRESETS = {FLAT, DAV, SAC, PRO, SKI};

    @NonNull public final String id;
    /**
     * Metres per hour up and down, and kilometres per hour on the flat. Up and down are zero when
     * climbing is not counted; FLAT also has no speed, and then walks at {@link #FLAT_SPEED_MS}.
     */
    public final double upPerHour;
    public final double downPerHour;
    public final double kmPerHour;

    public Pace(@NonNull final String id, final double upPerHour, final double downPerHour, final double kmPerHour) {
        this.id = id;
        this.upPerHour = upPerHour;
        this.downPerHour = downPerHour;
        this.kmPerHour = kmPerHour;
    }

    /** A pace that ignores elevation, at the given speed. */
    @NonNull
    public static Pace level(@NonNull final String id, final double kmPerHour) {
        return new Pace(id, 0, 0, kmPerHour);
    }

    /** Whether elevation is ignored. */
    public boolean isFlat() {
        return upPerHour <= 0 || downPerHour <= 0 || kmPerHour <= 0;
    }

    private double flatSpeedMs() {
        return kmPerHour > 0 ? kmPerHour / 3.6 : FLAT_SPEED_MS;
    }

    @NonNull
    public static Pace byId(@NonNull final String id) {
        for (final Pace p : PRESETS) {
            if (p.id.equals(id)) {
                return p;
            }
        }
        return FLAT;
    }

    /** Walking time in seconds for a whole course. Without elevation, only the horizontal part counts. */
    public double seconds(final double distanceM, final double ascentM, final double descentM) {
        if (isFlat()) {
            return distanceM / flatSpeedMs();
        }
        final double horizontal = distanceM / 1000.0 / kmPerHour * 3600.0;
        final double vertical = (ascentM / upPerHour + descentM / downPerHour) * 3600.0;
        return Math.max(horizontal, vertical) + Math.min(horizontal, vertical) / 2.0;
    }

    /** Relative effort of one stretch, used to spread the total time over the points. */
    double effort(final double distanceM, final double ascentM, final double descentM) {
        if (isFlat()) {
            return distanceM;
        }
        return distanceM / 1000.0 / kmPerHour + ascentM / upPerHour + descentM / downPerHour;
    }
}
