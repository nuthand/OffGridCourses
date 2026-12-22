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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import javax.xml.parsers.SAXParserFactory;

/**
 * Reads any supported route file. The format is recognised from the content, not the name or the
 * type the sharing app gave it, since apps label these files in many ways.
 */
public final class RouteFiles {

    public enum Format {
        GPX("application/gpx+xml"),
        KML("application/vnd.google-earth.kml+xml"),
        KMZ("application/vnd.google-earth.kmz"),
        ALPINEQUEST_ROUTE("application/octet-stream"),
        ALPINEQUEST_SET("application/octet-stream");

        /** The type to use when handing the file on to a map app. */
        @NonNull public final String mimeType;

        Format(@NonNull final String mimeType) {
            this.mimeType = mimeType;
        }
    }

    /** Why a file could not be read, so the app can say what to do about it. */
    public enum Problem {
        /** Not a route file the app knows, or damaged. */
        NOT_READABLE,
        /** An AlpineQuest route or set laid out differently, probably from another AlpineQuest version. */
        ALPINEQUEST_LAYOUT,
        /** Another AlpineQuest file type (track, single waypoint, area, landmark file). */
        ALPINEQUEST_OTHER,
        /** Far larger than any route file, such as a video picked by mistake. */
        TOO_LARGE,
    }

    public static final class ReadException extends Exception {
        @NonNull public final Problem problem;

        ReadException(@NonNull final Problem problem, final String message, @Nullable final Throwable cause) {
            super(message, cause);
            this.problem = problem;
        }
    }

    public static final class Result {
        @NonNull public final GpxFile file;
        @NonNull public final Format format;

        Result(@NonNull final GpxFile file, @NonNull final Format format) {
            this.file = file;
            this.format = format;
        }
    }

    /** AlpineQuest's other file types: tracks, single waypoints, areas and landmark files. */
    private static final java.util.Set<String> AQ_OTHER =
            new java.util.HashSet<>(java.util.Arrays.asList("trk", "wpt", "are", "ldk"));

    /** KMZ files are small; this stops a zip bomb from filling the phone's memory. */
    static final int MAX_KML_BYTES = 50 * 1024 * 1024;

    /** The largest file the app opens; it is read into memory as a whole. */
    public static final int MAX_FILE_BYTES = 50 * 1024 * 1024;

    private RouteFiles() {
    }

    /** All bytes of a file, stopping as soon as it is larger than {@link #MAX_FILE_BYTES}. */
    @NonNull
    public static byte[] readAll(@NonNull final InputStream in) throws IOException, ReadException {
        final byte[] bytes = readUpTo(in, MAX_FILE_BYTES);
        if (bytes == null) {
            throw new ReadException(Problem.TOO_LARGE, "More than " + MAX_FILE_BYTES + " bytes", null);
        }
        return bytes;
    }

    @NonNull
    public static Result read(@NonNull final byte[] bytes, @Nullable final String fileName) throws ReadException {
        final String ext = extension(fileName);
        if (AqReader.looksLikeAlpineQuest(bytes)) {
            // The file's name, when there is one, says what it is; otherwise its first bytes do.
            final AqReader.Kind kind;
            if (ext.equals("rte")) {
                kind = AqReader.Kind.ROUTE;
            } else if (ext.equals("set")) {
                kind = AqReader.Kind.SET;
            } else if (ext.isEmpty() || !AQ_OTHER.contains(ext)) {
                kind = AqReader.kindOf(bytes);
            } else {
                kind = null;
            }
            if (kind == null) {
                throw new ReadException(Problem.ALPINEQUEST_OTHER, "AlpineQuest file ." + ext + ", type " + bytes[2], null);
            }
            try {
                return new Result(AqReader.read(bytes, kind),
                        kind == AqReader.Kind.ROUTE ? Format.ALPINEQUEST_ROUTE : Format.ALPINEQUEST_SET);
            } catch (final AqReader.UnknownLayoutException e) {
                throw new ReadException(Problem.ALPINEQUEST_LAYOUT, e.getMessage(), e);
            }
        }
        if (isZip(bytes)) {
            return new Result(parseKml(kmlFromZip(bytes)), Format.KMZ);
        }
        final String root = rootElement(bytes);
        if ("kml".equals(root)) {
            return new Result(parseKml(bytes), Format.KML);
        }
        if ("gpx".equals(root)) {
            try {
                return new Result(GpxParser.parse(new ByteArrayInputStream(bytes)), Format.GPX);
            } catch (final GpxParser.GpxException e) {
                throw new ReadException(Problem.NOT_READABLE, e.getMessage(), e);
            }
        }
        throw new ReadException(Problem.NOT_READABLE, "Unknown content" + (root != null ? ", root element " + root : ""), null);
    }

    private static GpxFile parseKml(final byte[] bytes) throws ReadException {
        try {
            return KmlParser.parse(new ByteArrayInputStream(bytes));
        } catch (final GpxParser.GpxException e) {
            throw new ReadException(Problem.NOT_READABLE, e.getMessage(), e);
        }
    }

    static String extension(@Nullable final String fileName) {
        if (fileName == null) {
            return "";
        }
        final int dot = fileName.lastIndexOf('.');
        return dot >= 0 ? fileName.substring(dot + 1).trim().toLowerCase(Locale.ROOT) : "";
    }

    private static boolean isZip(final byte[] b) {
        return b.length >= 4 && b[0] == 'P' && b[1] == 'K' && b[2] == 3 && b[3] == 4;
    }

    /** The KML inside a KMZ: doc.kml if present, else the first .kml file. */
    private static byte[] kmlFromZip(final byte[] bytes) throws ReadException {
        byte[] first = null;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                final String name = entry.getName();
                if (entry.isDirectory() || !name.toLowerCase(Locale.ROOT).endsWith(".kml")) {
                    continue;
                }
                final byte[] kml = readLimited(zip);
                if (name.equalsIgnoreCase("doc.kml")) {
                    return kml;
                }
                if (first == null) {
                    first = kml;
                }
            }
        } catch (final IOException e) {
            throw new ReadException(Problem.NOT_READABLE, "Damaged KMZ: " + e.getMessage(), e);
        }
        if (first == null) {
            throw new ReadException(Problem.NOT_READABLE, "No KML inside the zip file", null);
        }
        return first;
    }

    private static byte[] readLimited(final InputStream in) throws IOException {
        final byte[] bytes = readUpTo(in, MAX_KML_BYTES);
        if (bytes == null) {
            throw new IOException("KML too large");
        }
        return bytes;
    }

    /** Everything in the stream, or null when that is more than max bytes. */
    @Nullable
    static byte[] readUpTo(final InputStream in, final int max) throws IOException {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        final byte[] buffer = new byte[16384];
        int n;
        while ((n = in.read(buffer)) > 0) {
            if (out.size() + n > max) {
                return null;
            }
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }

    private static final class Stop extends SAXException {
        final String root;

        Stop(final String root) {
            super("root");
            this.root = root;
        }
    }

    /** The name of the first XML element, or null if this is not XML. */
    @Nullable
    static String rootElement(final byte[] bytes) {
        try {
            final SAXParserFactory factory = SAXParserFactory.newInstance();
            factory.setNamespaceAware(true);
            GpxParser.trySetFeature(factory, "http://apache.org/xml/features/disallow-doctype-decl", true);
            GpxParser.trySetFeature(factory, "http://xml.org/sax/features/external-general-entities", false);
            GpxParser.trySetFeature(factory, "http://xml.org/sax/features/external-parameter-entities", false);
            factory.newSAXParser().parse(new InputSource(new ByteArrayInputStream(bytes)), new DefaultHandler() {
                @Override
                public void startElement(final String uri, final String localName, final String qName, final Attributes attributes)
                        throws SAXException {
                    throw new Stop(GpxParser.local(localName, qName));
                }
            });
        } catch (final Stop s) {
            return s.root;
        } catch (final Exception e) {
            return null;
        }
        return null;
    }
}
