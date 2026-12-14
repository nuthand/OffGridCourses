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
package io.github.nuthand.offgridcourses.fit;

import static io.github.nuthand.offgridcourses.fit.FitWriter.ENUM;
import static io.github.nuthand.offgridcourses.fit.FitWriter.SINT32;
import static io.github.nuthand.offgridcourses.fit.FitWriter.STRING;
import static io.github.nuthand.offgridcourses.fit.FitWriter.UINT16;
import static io.github.nuthand.offgridcourses.fit.FitWriter.UINT32;
import static io.github.nuthand.offgridcourses.fit.FitWriter.UINT32Z;
import static io.github.nuthand.offgridcourses.fit.FitWriter.fields;

import androidx.annotation.NonNull;

import java.util.List;

import io.github.nuthand.offgridcourses.fit.FitWriter.Field;

/**
 * Builds a FIT location file (waypoints) with the messages and field order of Gadgetbridge's
 * WaypointHelper, which the Forerunner 945 accepted: file_id, file_creator, then one location
 * message per waypoint. Gadgetbridge sends one waypoint per file; this file may hold several.
 */
public final class LocationFile {
    private static final int MANUFACTURER_GARMIN = 1;
    private static final int PRODUCT_DEVELOPMENT = 65534;
    private static final int FILE_TYPE_LOCATION = 8;

    private static final int MSG_FILE_ID = 0;
    private static final int MSG_FILE_CREATOR = 49;
    private static final int MSG_LOCATION = 29;

    /** FIT's "no value" for a uint16. */
    private static final int INVALID_UINT16 = 0xFFFF;

    public static final class Waypoint {
        @NonNull public final String name;
        public final double latitude;
        public final double longitude;
        /** Metres, or NaN without elevation. */
        public final double elevation;

        public Waypoint(@NonNull final String name, final double latitude, final double longitude, final double elevation) {
            this.name = name;
            this.latitude = latitude;
            this.longitude = longitude;
            this.elevation = elevation;
        }
    }

    private LocationFile() {
    }

    /**
     * @param waypoints   at least one; names should already be shortened to what the watch shows
     * @param productName the app name stored in the file
     * @param unixMillis  creation time, also each waypoint's timestamp
     */
    @NonNull
    public static byte[] build(@NonNull final List<Waypoint> waypoints, @NonNull final String productName,
                               final long unixMillis, final int softwareVersion) {
        if (waypoints.isEmpty()) {
            throw new IllegalArgumentException("No waypoints");
        }
        final long time = FitWriter.fitTime(unixMillis);
        final FitWriter w = new FitWriter();

        // Gadgetbridge's order for the file id of a location file.
        final List<Field> fileId = fields(
                new Field(3, 4, UINT32Z),   // serial_number
                new Field(4, 4, UINT32),    // time_created
                new Field(1, 2, UINT16),    // manufacturer
                new Field(2, 2, UINT16),    // product
                new Field(5, 2, UINT16),    // number
                new Field(0, 1, ENUM),      // type
                new Field(8, FitWriter.stringFieldSize(productName), STRING)); // product_name
        w.define(0, MSG_FILE_ID, fileId);
        w.data(0, fileId, 1, time, MANUFACTURER_GARMIN, PRODUCT_DEVELOPMENT, 1, FILE_TYPE_LOCATION, productName);

        final List<Field> creator = fields(new Field(0, 2, UINT16)); // software_version
        w.define(1, MSG_FILE_CREATOR, creator);
        w.data(1, creator, softwareVersion);

        int nameSize = 1;
        boolean anyElevation = false;
        for (final Waypoint p : waypoints) {
            nameSize = Math.max(nameSize, FitWriter.stringFieldSize(p.name));
            anyElevation |= !Double.isNaN(p.elevation);
        }
        final List<Field> location = fields(
                new Field(253, 4, UINT32),  // timestamp
                new Field(0, nameSize, STRING), // name
                new Field(1, 4, SINT32),    // position_lat
                new Field(2, 4, SINT32),    // position_long
                new Field(254, 2, UINT16)); // message_index
        if (anyElevation) {
            location.add(new Field(4, 2, UINT16)); // altitude, scale 5, offset 500
        }
        w.define(2, MSG_LOCATION, location);
        int index = 0;
        for (final Waypoint p : waypoints) {
            final int lat = FitWriter.semicircles(p.latitude);
            final int lon = FitWriter.semicircles(p.longitude);
            if (anyElevation) {
                final int alt = Double.isNaN(p.elevation) ? INVALID_UINT16 : CourseFile.encodeAltitude(p.elevation);
                w.data(2, location, time, p.name, lat, lon, index++, alt);
            } else {
                w.data(2, location, time, p.name, lat, lon, index++);
            }
        }
        return w.build();
    }
}
