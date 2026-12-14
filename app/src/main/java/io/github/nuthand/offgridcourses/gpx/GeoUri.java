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

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.nuthand.offgridcourses.course.Coordinates;

/**
 * Reads a geo: link (RFC 5870 and the Android variant), as map apps send when they open a
 * location in another app: {@code geo:lat,lon[,alt][;params][?q=lat,lon(Name)]}. Only the link
 * itself is read, never surrounding text.
 */
public final class GeoUri {

    private static final Pattern COORDS = Pattern.compile(
            "^\\s*([+-]?\\d+(?:\\.\\d+)?)\\s*,\\s*([+-]?\\d+(?:\\.\\d+)?)(?:\\s*,\\s*([+-]?\\d+(?:\\.\\d+)?))?");
    private static final Pattern LABEL = Pattern.compile("\\((.*)\\)\\s*$");

    private GeoUri() {
    }

    /** The waypoint in a geo: link, or null if there is no usable position. */
    @Nullable
    public static GpxFile.Waypoint parse(@Nullable final String uri) {
        if (uri == null) {
            return null;
        }
        final String s = uri.trim();
        if (!s.regionMatches(true, 0, "geo:", 0, 4)) {
            return null;
        }
        String rest = s.substring(4);
        if (rest.startsWith("//")) {
            rest = rest.substring(2);
        }
        String query = null;
        final int q = rest.indexOf('?');
        if (q >= 0) {
            query = rest.substring(q + 1);
            rest = rest.substring(0, q);
        }
        // Parameters such as ;u=10 or ;crs=wgs84 follow the coordinates.
        final int semi = rest.indexOf(';');
        String label = null;
        String path = semi >= 0 ? rest.substring(0, semi) : rest;
        final Matcher pathLabel = LABEL.matcher(decode(path, false));
        if (pathLabel.find()) {
            label = pathLabel.group(1);
        }
        path = decode(path, false);

        double lat = Double.NaN;
        double lon = Double.NaN;
        double alt = Double.NaN;
        final Matcher m = COORDS.matcher(path);
        if (m.find()) {
            lat = Double.parseDouble(m.group(1));
            lon = Double.parseDouble(m.group(2));
            if (m.group(3) != null) {
                alt = Double.parseDouble(m.group(3));
            }
        }

        // q=lat,lon(Name): the name, and the position when the link itself has 0,0.
        final String qValue = queryParameter(query, "q");
        if (qValue != null) {
            final Matcher qm = COORDS.matcher(qValue);
            final Matcher ql = LABEL.matcher(qValue);
            if (ql.find()) {
                label = ql.group(1);
            }
            if (qm.find() && (Double.isNaN(lat) || (lat == 0 && lon == 0))) {
                lat = Double.parseDouble(qm.group(1));
                lon = Double.parseDouble(qm.group(2));
                if (qm.group(3) != null) {
                    alt = Double.parseDouble(qm.group(3));
                }
            }
        }
        if (Double.isNaN(lat) || Double.isNaN(lon) || lat < -90 || lat > 90 || lon < -180 || lon > 180
                || (lat == 0 && lon == 0)) {
            return null;
        }
        // Some apps (AlpineQuest) put the position itself where the name belongs: that is no name.
        String name = label != null && !label.trim().isEmpty() ? label.trim() : null;
        if (name != null && Coordinates.detect(name) != null) {
            name = null;
        }
        return new GpxFile.Waypoint(name, new GpxFile.Point(lat, lon, alt));
    }

    @Nullable
    private static String queryParameter(@Nullable final String query, @NonNull final String key) {
        if (query == null) {
            return null;
        }
        for (final String part : query.split("&")) {
            final int eq = part.indexOf('=');
            final String k = eq >= 0 ? part.substring(0, eq) : part;
            if (k.equalsIgnoreCase(key)) {
                return decode(eq >= 0 ? part.substring(eq + 1) : "", true);
            }
        }
        return null;
    }

    /** Percent-decoding as UTF-8; in a query, '+' is a space. Broken escapes are kept as they are. */
    static String decode(final String s, final boolean plusIsSpace) {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        final byte[] in = s.getBytes(StandardCharsets.UTF_8);
        for (int i = 0; i < in.length; i++) {
            final byte c = in[i];
            if (c == '%' && i + 2 < in.length && hex(in[i + 1]) >= 0 && hex(in[i + 2]) >= 0) {
                out.write(hex(in[i + 1]) * 16 + hex(in[i + 2]));
                i += 2;
            } else if (c == '+' && plusIsSpace) {
                out.write(' ');
            } else {
                out.write(c);
            }
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private static int hex(final byte c) {
        if (c >= '0' && c <= '9') return c - '0';
        if (c >= 'a' && c <= 'f') return c - 'a' + 10;
        if (c >= 'A' && c <= 'F') return c - 'A' + 10;
        return -1;
    }

    private static final Pattern FIND_GEO = Pattern.compile("geo:[^\\s]+", Pattern.CASE_INSENSITIVE);
    private static final Pattern QUOTED = Pattern.compile("[\"“„«‹]([^\"“”„«»‹›]{1,64})[\"”“»›]");

    /**
     * A waypoint from copied text that contains a geo: link, as AlpineQuest's Share text does:
     * {@code De locatie van "Ext. 1" is geo:39.781306,2.89846 https://…}. The name comes from the
     * link, else from the first quoted words. Only used for the Paste button, never for shared text.
     */
    @Nullable
    public static GpxFile.Waypoint fromText(@Nullable final String text) {
        if (text == null) {
            return null;
        }
        final Matcher m = FIND_GEO.matcher(text);
        if (!m.find()) {
            return null;
        }
        final GpxFile.Waypoint w = parse(m.group());
        if (w == null || w.name != null) {
            return w;
        }
        final Matcher q = QUOTED.matcher(text);
        if (q.find()) {
            final String name = q.group(1).trim();
            if (!name.isEmpty() && Coordinates.detect(name) == null) {
                return new GpxFile.Waypoint(name, w.point);
            }
        }
        return w;
    }
}
