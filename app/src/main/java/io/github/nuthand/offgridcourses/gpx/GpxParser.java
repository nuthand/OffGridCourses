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
 * Reads GPX 1.0 and 1.1 with a streaming SAX parser, so large files need little memory. Element
 * names are matched without their namespace, since apps write both versions and some write none.
 * Extensions (for example OsmAnd's) are skipped for now.
 */
public final class GpxParser {

    public static final class GpxException extends Exception {
        public GpxException(final String message, final Throwable cause) {
            super(message, cause);
        }
    }

    private GpxParser() {
    }

    @NonNull
    public static GpxFile parse(@NonNull final InputStream in) throws GpxException {
        final Handler handler = new Handler();
        try {
            final SAXParserFactory factory = SAXParserFactory.newInstance();
            factory.setNamespaceAware(true);
            trySetFeature(factory, "http://apache.org/xml/features/disallow-doctype-decl", true);
            trySetFeature(factory, "http://xml.org/sax/features/external-general-entities", false);
            trySetFeature(factory, "http://xml.org/sax/features/external-parameter-entities", false);
            final SAXParser parser = factory.newSAXParser();
            parser.parse(new InputSource(in), handler);
        } catch (final SAXException | ParserConfigurationException | IOException | RuntimeException e) {
            throw new GpxException("Not a readable GPX file", e);
        }
        if (!handler.sawGpx) {
            throw new GpxException("Not a GPX file", null);
        }
        return new GpxFile(handler.metadataName, handler.items, handler.waypoints);
    }

    /** An element's name without its namespace prefix. */
    static String local(final String localName, final String qName) {
        if (localName != null && !localName.isEmpty()) {
            return localName;
        }
        final int colon = qName.indexOf(':');
        return colon >= 0 ? qName.substring(colon + 1) : qName;
    }

    static void trySetFeature(final SAXParserFactory factory, final String feature, final boolean value) {
        try {
            factory.setFeature(feature, value);
        } catch (final Exception ignored) {
            // Not every parser knows every feature; Android's does not resolve external entities anyway.
        }
    }

    private static final class Handler extends DefaultHandler {
        boolean sawGpx;
        String metadataName;
        final List<GpxFile.Item> items = new ArrayList<>();
        final List<GpxFile.Waypoint> waypoints = new ArrayList<>();

        private final List<String> path = new ArrayList<>();
        private final StringBuilder text = new StringBuilder();

        // Current track, route or waypoint.
        private List<GpxFile.Point> points;
        private String itemName;
        private int segments;
        private double lat = Double.NaN;
        private double lon = Double.NaN;
        private double ele = Double.NaN;
        private String wptName;

        private String parent() {
            return path.size() >= 2 ? path.get(path.size() - 2) : "";
        }

        @Override
        public void startElement(final String uri, final String localName, final String qName, final Attributes attributes) {
            final String name = local(localName, qName);
            path.add(name);
            text.setLength(0);
            switch (name) {
                case "gpx":
                    sawGpx = true;
                    break;
                case "trk":
                case "rte":
                    points = new ArrayList<>();
                    itemName = null;
                    segments = 0;
                    break;
                case "trkseg":
                    segments++;
                    break;
                case "trkpt":
                case "rtept":
                case "wpt":
                    lat = parseDouble(attributes.getValue("lat"));
                    lon = parseDouble(attributes.getValue("lon"));
                    ele = Double.NaN;
                    wptName = null;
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
            final String name = local(localName, qName);
            final String parent = parent();
            final String value = text.toString().trim();
            switch (name) {
                case "name":
                    if (!value.isEmpty()) {
                        if (parent.equals("metadata") || (parent.equals("gpx") && metadataName == null)) {
                            metadataName = value; // GPX 1.0 has the file name directly under gpx
                        } else if (parent.equals("trk") || parent.equals("rte")) {
                            itemName = value;
                        } else if (parent.equals("wpt")) {
                            wptName = value;
                        }
                    }
                    break;
                case "ele":
                    if (parent.equals("trkpt") || parent.equals("rtept") || parent.equals("wpt")) {
                        ele = parseDouble(value);
                    }
                    break;
                case "trkpt":
                case "rtept":
                    if (points != null && validPosition()) {
                        points.add(new GpxFile.Point(lat, lon, ele));
                    }
                    break;
                case "wpt":
                    if (validPosition()) {
                        waypoints.add(new GpxFile.Waypoint(wptName, new GpxFile.Point(lat, lon, ele)));
                    }
                    break;
                case "trk":
                    if (points != null && !points.isEmpty()) {
                        items.add(new GpxFile.Item(GpxFile.Kind.TRACK, itemName, points, Math.max(1, segments)));
                    }
                    points = null;
                    break;
                case "rte":
                    if (points != null && !points.isEmpty()) {
                        items.add(new GpxFile.Item(GpxFile.Kind.ROUTE, itemName, points, 1));
                    }
                    points = null;
                    break;
                default:
                    break;
            }
            path.remove(path.size() - 1);
            text.setLength(0);
        }

        private boolean validPosition() {
            return !Double.isNaN(lat) && !Double.isNaN(lon)
                    && lat >= -90 && lat <= 90 && lon >= -180 && lon <= 180;
        }

        private static double parseDouble(@Nullable final String s) {
            if (s == null) {
                return Double.NaN;
            }
            try {
                return Double.parseDouble(s.trim());
            } catch (final NumberFormatException e) {
                return Double.NaN;
            }
        }
    }
}
