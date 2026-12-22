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

import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParser;
import javax.xml.parsers.SAXParserFactory;

/**
 * Reads KML: each Placemark with lines (LineString, gx:Track, also inside MultiGeometry or
 * gx:MultiTrack) becomes one track, and each Placemark with a Point becomes a waypoint. Folder and
 * Document names are not used: what apps put there varies too much. Polygons are skipped.
 */
public final class KmlParser {

    private KmlParser() {
    }

    @NonNull
    public static GpxFile parse(@NonNull final InputStream in) throws GpxParser.GpxException {
        final Handler handler = new Handler();
        try {
            final SAXParserFactory factory = SAXParserFactory.newInstance();
            factory.setNamespaceAware(true);
            GpxParser.trySetFeature(factory, "http://apache.org/xml/features/disallow-doctype-decl", true);
            GpxParser.trySetFeature(factory, "http://xml.org/sax/features/external-general-entities", false);
            GpxParser.trySetFeature(factory, "http://xml.org/sax/features/external-parameter-entities", false);
            final SAXParser parser = factory.newSAXParser();
            parser.parse(new InputSource(in), handler);
        } catch (final SAXException | ParserConfigurationException | IOException | RuntimeException e) {
            throw new GpxParser.GpxException("Not a readable KML file", e);
        }
        if (!handler.sawKml) {
            throw new GpxParser.GpxException("Not a KML file", null);
        }
        return new GpxFile(null, handler.items, handler.waypoints);
    }

    private static final class Handler extends DefaultHandler {
        boolean sawKml;
        final List<GpxFile.Item> items = new ArrayList<>();
        final List<GpxFile.Waypoint> waypoints = new ArrayList<>();

        private final StringBuilder text = new StringBuilder();
        private final List<String> path = new ArrayList<>();

        // Current Placemark.
        private boolean inPlacemark;
        private String placemarkName;
        private final List<List<GpxFile.Point>> lines = new ArrayList<>();
        private GpxFile.Point point;

        // Current gx:Track, whose positions come one per gx:coord.
        private List<GpxFile.Point> track;

        private String parent() {
            return path.size() >= 2 ? path.get(path.size() - 2) : "";
        }

        private boolean inside(final String name) {
            for (int i = 0; i < path.size() - 1; i++) {
                if (path.get(i).equals(name)) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void startElement(final String uri, final String localName, final String qName, final Attributes attributes) {
            final String name = GpxParser.local(localName, qName);
            path.add(name);
            text.setLength(0);
            switch (name) {
                case "kml":
                    sawKml = true;
                    break;
                case "Placemark":
                    inPlacemark = true;
                    placemarkName = null;
                    lines.clear();
                    point = null;
                    break;
                case "Track":
                    track = new ArrayList<>();
                    break;
                default:
                    break;
            }
        }

        @Override
        public void characters(final char[] ch, final int start, final int length) {
            text.append(ch, start, length);
        }

        @Override
        public void endElement(final String uri, final String localName, final String qName) {
            final String name = GpxParser.local(localName, qName);
            final String parent = parent();
            final String value = text.toString().trim();
            switch (name) {
                case "name":
                    if (inPlacemark && parent.equals("Placemark") && !value.isEmpty()) {
                        placemarkName = value;
                    }
                    break;
                case "coordinates":
                    if (!inPlacemark || inside("Polygon")) {
                        break;
                    }
                    if (parent.equals("LineString")) {
                        final List<GpxFile.Point> line = parseCoordinates(value);
                        if (!line.isEmpty()) {
                            lines.add(line);
                        }
                    } else if (parent.equals("Point")) {
                        final List<GpxFile.Point> one = parseCoordinates(value);
                        if (!one.isEmpty()) {
                            point = one.get(0);
                        }
                    }
                    break;
                case "coord":
                    if (track != null) {
                        final GpxFile.Point p = parseCoord(value);
                        if (p != null) {
                            track.add(p);
                        }
                    }
                    break;
                case "Track":
                    if (inPlacemark && track != null && !track.isEmpty()) {
                        lines.add(track);
                    }
                    track = null;
                    break;
                case "Placemark":
                    finishPlacemark();
                    inPlacemark = false;
                    break;
                default:
                    break;
            }
            path.remove(path.size() - 1);
            text.setLength(0);
        }

        private void finishPlacemark() {
            if (!lines.isEmpty()) {
                final List<GpxFile.Point> all = new ArrayList<>();
                for (final List<GpxFile.Point> line : lines) {
                    all.addAll(line);
                }
                items.add(new GpxFile.Item(GpxFile.Kind.TRACK, placemarkName, withoutFlatZero(all), lines.size()));
            } else if (point != null) {
                // Altitude 0 is what apps write when they have none, as with lines.
                waypoints.add(new GpxFile.Waypoint(placemarkName, withoutFlatZero(java.util.Collections.singletonList(point)).get(0)));
            }
        }
    }

    /**
     * Many apps write altitude 0 for every point when they have none; that is no elevation,
     * not a course at sea level.
     */
    static List<GpxFile.Point> withoutFlatZero(final List<GpxFile.Point> points) {
        for (final GpxFile.Point p : points) {
            if (p.hasElevation() && p.elevation != 0) {
                return points;
            }
        }
        final List<GpxFile.Point> out = new ArrayList<>(points.size());
        for (final GpxFile.Point p : points) {
            out.add(new GpxFile.Point(p.latitude, p.longitude, Double.NaN));
        }
        return out;
    }

    /** KML coordinates: "lon,lat[,alt]" tuples separated by white space. */
    static List<GpxFile.Point> parseCoordinates(final String text) {
        final List<GpxFile.Point> out = new ArrayList<>();
        for (final String tuple : text.trim().split("\\s+")) {
            if (tuple.isEmpty()) {
                continue;
            }
            final String[] parts = tuple.split(",");
            if (parts.length < 2) {
                continue;
            }
            final GpxFile.Point p = point(parts[0], parts[1], parts.length >= 3 ? parts[2] : null);
            if (p != null) {
                out.add(p);
            }
        }
        return out;
    }

    /** A gx:coord: "lon lat [alt]" separated by spaces. */
    @Nullable
    static GpxFile.Point parseCoord(final String text) {
        final String[] parts = text.trim().split("\\s+");
        if (parts.length < 2) {
            return null;
        }
        return point(parts[0], parts[1], parts.length >= 3 ? parts[2] : null);
    }

    @Nullable
    private static GpxFile.Point point(final String lonText, final String latText, @Nullable final String altText) {
        try {
            final double lon = Double.parseDouble(lonText);
            final double lat = Double.parseDouble(latText);
            if (Double.isNaN(lat) || Double.isNaN(lon) || lat < -90 || lat > 90 || lon < -180 || lon > 180) {
                return null;
            }
            double alt = Double.NaN;
            if (altText != null) {
                try {
                    alt = Double.parseDouble(altText);
                } catch (final NumberFormatException ignored) {
                    // Position without altitude.
                }
            }
            return new GpxFile.Point(lat, lon, alt);
        } catch (final NumberFormatException e) {
            return null;
        }
    }
}
