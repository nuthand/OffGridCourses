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

import java.util.List;

import io.github.nuthand.offgridcourses.gpx.GpxFile;

/**
 * A track or route reduced for drawing on screen: the line in metres east and north of its centre,
 * and an elevation profile against distance. Nothing here goes to the watch.
 */
public final class RouteShape {
    /** Metres per degree of latitude, close enough for a preview. */
    private static final double M_PER_DEG = 111_195.0;

    /** Line, metres east (x) and north (y) of the centre. */
    @NonNull public final float[] xs;
    @NonNull public final float[] ys;
    public final float minX;
    public final float maxX;
    public final float minY;
    public final float maxY;

    /** Elevation profile; empty when not every point has an elevation. */
    @NonNull public final float[] profileDistM;
    @NonNull public final float[] profileElevM;
    public final float minElevM;
    public final float maxElevM;

    private final double lat0;
    private final double lon0;
    private final double cosLat0;

    private RouteShape(final float[] xs, final float[] ys, final float[] profileDistM, final float[] profileElevM,
                       final double lat0, final double lon0) {
        this.xs = xs;
        this.ys = ys;
        this.profileDistM = profileDistM;
        this.profileElevM = profileElevM;
        this.lat0 = lat0;
        this.lon0 = lon0;
        this.cosLat0 = Math.cos(Math.toRadians(lat0));
        float x0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y0 = Float.MAX_VALUE, y1 = -Float.MAX_VALUE;
        for (int i = 0; i < xs.length; i++) {
            x0 = Math.min(x0, xs[i]);
            x1 = Math.max(x1, xs[i]);
            y0 = Math.min(y0, ys[i]);
            y1 = Math.max(y1, ys[i]);
        }
        minX = xs.length == 0 ? 0 : x0;
        maxX = xs.length == 0 ? 0 : x1;
        minY = ys.length == 0 ? 0 : y0;
        maxY = ys.length == 0 ? 0 : y1;
        float e0 = Float.MAX_VALUE, e1 = -Float.MAX_VALUE;
        for (final float e : profileElevM) {
            e0 = Math.min(e0, e);
            e1 = Math.max(e1, e);
        }
        minElevM = profileElevM.length == 0 ? 0 : e0;
        maxElevM = profileElevM.length == 0 ? 0 : e1;
    }

    public boolean hasProfile() {
        return profileDistM.length >= 2;
    }

    /** Metres east of the centre, for a waypoint. */
    public float x(final double lat, final double lon) {
        return (float) ((lon - lon0) * M_PER_DEG * cosLat0);
    }

    /** Metres north of the centre, for a waypoint. */
    public float y(final double lat, final double lon) {
        return (float) ((lat - lat0) * M_PER_DEG);
    }

    /**
     * @param maxLinePoints    the most points kept for the line; the first and last are always kept
     * @param maxProfilePoints the most points kept for the profile
     */
    @NonNull
    public static RouteShape of(@NonNull final List<GpxFile.Point> points, final int maxLinePoints, final int maxProfilePoints) {
        final int n = points.size();
        if (n == 0) {
            return new RouteShape(new float[0], new float[0], new float[0], new float[0], 0, 0);
        }
        double latMin = 90, latMax = -90, lonMin = 180, lonMax = -180;
        for (final GpxFile.Point p : points) {
            latMin = Math.min(latMin, p.latitude);
            latMax = Math.max(latMax, p.latitude);
            lonMin = Math.min(lonMin, p.longitude);
            lonMax = Math.max(lonMax, p.longitude);
        }
        return of(points, maxLinePoints, maxProfilePoints, (latMin + latMax) / 2, (lonMin + lonMax) / 2);
    }

    /** The middle of everything in a file, so all its tracks and routes share one projection. */
    @NonNull
    public static double[] centre(@NonNull final List<GpxFile.Item> items) {
        return centre(items, java.util.Collections.<GpxFile.Point>emptyList());
    }

    /** The middle of the tracks and routes and some extra points, such as waypoints. */
    @NonNull
    public static double[] centre(@NonNull final List<GpxFile.Item> items, @NonNull final List<GpxFile.Point> extra) {
        final List<List<GpxFile.Point>> all = new java.util.ArrayList<>();
        for (final GpxFile.Item item : items) {
            all.add(item.points);
        }
        all.add(extra);
        double latMin = 90, latMax = -90, lonMin = 180, lonMax = -180;
        boolean any = false;
        for (final List<GpxFile.Point> points : all) {
            for (final GpxFile.Point p : points) {
                latMin = Math.min(latMin, p.latitude);
                latMax = Math.max(latMax, p.latitude);
                lonMin = Math.min(lonMin, p.longitude);
                lonMax = Math.max(lonMax, p.longitude);
                any = true;
            }
        }
        return any ? new double[]{(latMin + latMax) / 2, (lonMin + lonMax) / 2} : new double[]{0, 0};
    }

    /** Like {@link #of(List, int, int)}, projected around a given centre. */
    @NonNull
    public static RouteShape of(@NonNull final List<GpxFile.Point> original, final int maxLinePoints, final int maxProfilePoints,
                                final double lat0, final double lon0) {
        // With short gaps in the heights filled, as in the course itself.
        final List<GpxFile.Point> points = Heights.fill(original);
        final int n = points.size();
        if (n == 0) {
            return new RouteShape(new float[0], new float[0], new float[0], new float[0], lat0, lon0);
        }
        boolean allElevation = true;
        for (final GpxFile.Point p : points) {
            allElevation &= !Double.isNaN(p.elevation);
        }
        final double cos = Math.cos(Math.toRadians(lat0));

        final int[] line = pick(n, maxLinePoints);
        final float[] xs = new float[line.length];
        final float[] ys = new float[line.length];
        for (int i = 0; i < line.length; i++) {
            final GpxFile.Point p = points.get(line[i]);
            xs[i] = (float) ((p.longitude - lon0) * M_PER_DEG * cos);
            ys[i] = (float) ((p.latitude - lat0) * M_PER_DEG);
        }

        float[] dist = new float[0];
        float[] elev = new float[0];
        if (allElevation && n >= 2) {
            final double[] cumulative = new double[n];
            for (int i = 1; i < n; i++) {
                final GpxFile.Point a = points.get(i - 1);
                final GpxFile.Point b = points.get(i);
                cumulative[i] = cumulative[i - 1] + Geo.distance(a.latitude, a.longitude, b.latitude, b.longitude);
            }
            final int[] profile = withExtremes(pick(n, maxProfilePoints), points);
            dist = new float[profile.length];
            elev = new float[profile.length];
            for (int i = 0; i < profile.length; i++) {
                dist[i] = (float) cumulative[profile[i]];
                elev[i] = (float) points.get(profile[i]).elevation;
            }
        }
        return new RouteShape(xs, ys, dist, elev, lat0, lon0);
    }

    /**
     * The picked indexes with the lowest and highest point among them, so the heights shown are the
     * real ones: each takes the place of the nearest pick, never the first or last.
     */
    private static int[] withExtremes(final int[] picked, final List<GpxFile.Point> points) {
        if (picked.length == points.size() || picked.length < 4) {
            return picked;
        }
        int low = 0;
        int high = 0;
        for (int i = 1; i < points.size(); i++) {
            if (points.get(i).elevation < points.get(low).elevation) low = i;
            if (points.get(i).elevation > points.get(high).elevation) high = i;
        }
        final int taken = replaceNearest(picked, low, -1);
        replaceNearest(picked, high, taken);
        java.util.Arrays.sort(picked);
        return picked;
    }

    /** Puts an index in place of the nearest one, except the ends and one position; returns where. */
    private static int replaceNearest(final int[] picked, final int index, final int except) {
        int best = -1;
        for (int i = 0; i < picked.length; i++) {
            if (picked[i] == index) {
                return i;
            }
            if (i > 0 && i < picked.length - 1 && i != except
                    && (best < 0 || Math.abs(picked[i] - index) < Math.abs(picked[best] - index))) {
                best = i;
            }
        }
        picked[best] = index;
        return best;
    }

    /** Evenly spread indexes into 0..n-1, always with the first and last. */
    static int[] pick(final int n, final int max) {
        if (n <= max || max < 2) {
            final int[] all = new int[n];
            for (int i = 0; i < n; i++) {
                all[i] = i;
            }
            return all;
        }
        final int[] out = new int[max];
        for (int i = 0; i < max; i++) {
            out[i] = (int) Math.round((double) i * (n - 1) / (max - 1));
        }
        return out;
    }
}
