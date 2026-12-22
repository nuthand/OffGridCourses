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
package io.github.nuthand.offgridcourses.protocol;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.SortedSet;

/**
 * Byte-level checks against messages captured from a Forerunner 945 talking to Gadgetbridge, so
 * the port produces exactly what the watch already accepted.
 */
public class ProtocolTest {

    static byte[] hex(final String s) {
        final byte[] out = new byte[s.length() / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16);
        }
        return out;
    }

    @Test
    public void systemEventsMatchCapturedBytes() {
        assertEquals("0800A6130700D035", PLog.hex(Gfdi.systemEvent(Gfdi.SystemEvent.HOST_DID_ENTER_BACKGROUND, 0)));
        assertEquals("0800A6130600D1A5", PLog.hex(Gfdi.systemEvent(Gfdi.SystemEvent.HOST_DID_ENTER_FOREGROUND, 0)));
        assertEquals("0800A6130000D205", PLog.hex(Gfdi.systemEvent(Gfdi.SystemEvent.SYNC_COMPLETE, 0)));
    }

    @Test
    public void acknowledgementsMatchCapturedBytes() {
        assertEquals("09008813AD1300E14A", PLog.hex(Gfdi.status(Gfdi.SYNCHRONIZATION, Gfdi.Status.ACK)));
        assertEquals("090088139613009087", PLog.hex(Gfdi.status(Gfdi.WEATHER_REQUEST, Gfdi.Status.ACK)));
    }

    @Test
    public void parsesCapturedResponse() {
        final Gfdi.Message message = Gfdi.Message.parse(hex("0A008813A6130000C879"));
        assertNotNull(message);
        assertEquals(Gfdi.RESPONSE, message.type);
        assertEquals(Gfdi.SYSTEM_EVENT, message.readShort());
        assertEquals(Gfdi.Status.ACK, Gfdi.Status.fromCode(message.readByte()));
        assertEquals(1, message.remaining()); // trailing byte the watch adds
    }

    @Test
    public void rejectsBadCrc() {
        assertNull(Gfdi.Message.parse(hex("0A008813A6130000C878")));
    }

    @Test
    public void expandsCompressedType() {
        // 0x8025 is the compressed form of 5000 + 0x25 = 5037, SYNCHRONIZATION.
        final byte[] msg = new Gfdi.Writer(0x8025).writeByte(1).build();
        final Gfdi.Message parsed = Gfdi.Message.parse(msg);
        assertNotNull(parsed);
        assertEquals(Gfdi.SYNCHRONIZATION, parsed.type);
    }

    @Test
    public void cobsRoundTrip() {
        final byte[] original = hex("0800A6130000D205");
        final byte[] encoded = CobsCoDec.encode(original);
        assertEquals(0, encoded[0]);
        assertEquals(0, encoded[encoded.length - 1]);
        final CobsCoDec codec = new CobsCoDec();
        codec.receivedBytes(encoded);
        assertArrayEquals(original, codec.retrieveMessage());
    }

    /** Two messages, received in every possible split into notifications: both always arrive. */
    @Test
    public void cobsFramesWhereverNotificationsSplit() {
        final byte[] one = Gfdi.systemEvent(Gfdi.SystemEvent.SYNC_READY, 0);
        final byte[] two = new byte[600];
        for (int i = 0; i < two.length; i++) {
            two[i] = (byte) (i % 300); // some zeros, and a run longer than one COBS block
        }
        final byte[] a = CobsCoDec.encode(one);
        final byte[] b = CobsCoDec.encode(two);
        final byte[] all = java.util.Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, all, a.length, b.length);
        for (int i = 0; i <= all.length; i++) {
            final CobsCoDec codec = new CobsCoDec();
            final List<byte[]> got = new ArrayList<>();
            for (final byte[] part : new byte[][]{java.util.Arrays.copyOfRange(all, 0, i), java.util.Arrays.copyOfRange(all, i, all.length)}) {
                codec.receivedBytes(part);
                byte[] m;
                while ((m = codec.retrieveMessage()) != null) {
                    got.add(m);
                    codec.receivedBytes(new byte[0]);
                }
            }
            assertEquals("split at " + i, 2, got.size());
            assertArrayEquals(one, got.get(0));
            assertArrayEquals(two, got.get(1));
        }
    }

    /** A frame that lost its start or its end costs only itself, not the next one. */
    @Test
    public void cobsRecoversAfterALostNotification() {
        final byte[] message = Gfdi.systemEvent(Gfdi.SystemEvent.SYNC_READY, 0);
        final byte[] frame = CobsCoDec.encode(message);
        for (int lost = 1; lost < frame.length; lost++) {
            for (final boolean start : new boolean[]{true, false}) {
                final CobsCoDec codec = new CobsCoDec();
                codec.receivedBytes(start ? java.util.Arrays.copyOfRange(frame, lost, frame.length)
                        : java.util.Arrays.copyOfRange(frame, 0, frame.length - lost));
                codec.retrieveMessage();
                codec.receivedBytes(frame);
                byte[] last = null;
                byte[] m;
                while ((m = codec.retrieveMessage()) != null) {
                    last = m;
                    codec.receivedBytes(new byte[0]);
                }
                assertArrayEquals((start ? "start" : "end") + " lost " + lost, message, last);
            }
        }
    }

    @Test
    public void capabilitiesRoundTrip() {
        final byte[] bits = GarminCapability.setToBinary(GarminCapability.OUR_CAPABILITIES);
        assertEquals(17, bits.length);
        final SortedSet<GarminCapability> back = GarminCapability.setFromBinary(bits);
        assertEquals(GarminCapability.OUR_CAPABILITIES, back);
        assertTrue(back.contains(GarminCapability.COURSE_DOWNLOAD));
    }

    /** Records writes and link events for the multi-link test. */
    static final class Recorder implements GfdiLink.GattWriter, GfdiLink.Listener {
        final List<byte[]> writes = new ArrayList<>();
        final List<byte[]> messages = new ArrayList<>();
        String opened;

        @Override
        public void write(final String task, final byte[] data) {
            writes.add(data);
        }

        @Override
        public void onGfdiOpen(final String description) {
            opened = description;
        }

        @Override
        public void onGfdiMessage(final byte[] message) {
            messages.add(message);
        }

        @Override
        public void onGfdiClosed(final String reason) {
        }
    }

    private static byte[] handleMessage(final int type, final String rest) {
        final java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(10 + rest.length() / 2).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        b.put((byte) 0).put((byte) type).putLong(MultiLinkV2.CLIENT_ID).put(hex(rest));
        return b.array();
    }

    @Test
    public void multiLinkHandshakeAndFraming() {
        final Recorder r = new Recorder();
        final MultiLinkV2 link = new MultiLinkV2(r, r, true);
        link.setMaxWriteSize(20);
        link.start();
        assertArrayEquals(MultiLinkV2.closeAllServices(), r.writes.get(0));

        // Close-all reply for our client -> register GFDI, asking for the reliable layer.
        link.onNotification(handleMessage(6, "0000"));
        assertArrayEquals(MultiLinkV2.registerService((short) 1, true), r.writes.get(1));

        // A reply for another client (Gadgetbridge uses 2) is ignored.
        final java.nio.ByteBuffer other = java.nio.ByteBuffer.allocate(15).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        other.put((byte) 0).put((byte) 1).putLong(2L).putShort((short) 1).put((byte) 0).put((byte) 0x55).put((byte) 0);
        link.onNotification(other.array());
        assertNull(r.opened);

        // Register reply: GFDI on handle 0x48, no reliable layer (what the 945 did).
        link.onNotification(handleMessage(1, "01000048" + "00"));
        assertNotNull(r.opened);
        assertEquals(Integer.valueOf(0x48), link.getGfdiHandle());

        // Incoming GFDI split over two notifications.
        final byte[] gfdi = hex("0A008813A6130000C879");
        final byte[] cobs = CobsCoDec.encode(gfdi);
        final byte[] part1 = new byte[1 + 5];
        part1[0] = 0x48;
        System.arraycopy(cobs, 0, part1, 1, 5);
        final byte[] part2 = new byte[1 + cobs.length - 5];
        part2[0] = 0x48;
        System.arraycopy(cobs, 5, part2, 1, cobs.length - 5);
        link.onNotification(part1);
        assertEquals(0, r.messages.size());
        link.onNotification(part2);
        assertEquals(1, r.messages.size());
        assertArrayEquals(gfdi, r.messages.get(0));

        // Outgoing: COBS frame split into writes of at most 20 bytes, each prefixed by the handle.
        final byte[] big = new Gfdi.Writer(Gfdi.CONFIGURATION).writeByte(17).writeBytes(new byte[17]).build();
        final int before = r.writes.size();
        link.sendGfdi("test", big);
        final java.io.ByteArrayOutputStream joined = new java.io.ByteArrayOutputStream();
        for (int i = before; i < r.writes.size(); i++) {
            final byte[] w = r.writes.get(i);
            assertTrue(w.length <= 20);
            assertEquals(0x48, w[0] & 0xff);
            joined.write(w, 1, w.length - 1);
        }
        assertArrayEquals(CobsCoDec.encode(big), joined.toByteArray());
    }

    @Test
    public void sessionAnswersDeviceInformationAndConfiguration() {
        final List<byte[]> sent = new ArrayList<>();
        final GfdiLink fakeLink = new GfdiLink() {
            @Override public void start() { }
            @Override public void sendGfdi(final String task, final byte[] message) { sent.add(message); }
            @Override public void onNotification(final byte[] value) { }
            @Override public void setMaxWriteSize(final int maxWriteSize) { }
            @Override public void closeAll() { }
            @Override public void onDisconnected() { }
            @Override public String describe() { return "fake"; }
        };
        final WatchSession.DeviceInfo[] info = new WatchSession.DeviceInfo[1];
        final List<SortedSet<GarminCapability>> caps = new ArrayList<>();
        final WatchSession session = new WatchSession(fakeLink, new WatchSession.Listener() {
            @Override public void onDeviceInfo(final WatchSession.DeviceInfo i) { info[0] = i; }
            @Override public void onCapabilities(final SortedSet<GarminCapability> c) { caps.add(c); }
            @Override public void onSupportedFileTypes(final List<WatchSession.FileTypeEntry> f) { }
        }, "Pixel", "Google", "husky");

        final byte[] deviceInfo = new Gfdi.Writer(Gfdi.DEVICE_INFORMATION)
                .writeShort(112).writeShort(3113).writeInt(123456).writeShort(1210).writeShort(400)
                .writeString("Forerunner 945").writeString("Forerunner 945").writeString("Forerunner 945")
                .build();
        session.onMessage(deviceInfo);
        assertNotNull(info[0]);
        assertEquals(400, info[0].maxPacketSize);
        assertEquals("12.10", info[0].softwareVersion);
        assertEquals(2, sent.size());
        assertArrayEquals(Gfdi.status(Gfdi.DEVICE_INFORMATION, Gfdi.Status.ACK), sent.get(0));
        final Gfdi.Message reply = Gfdi.Message.parse(sent.get(1));
        assertNotNull(reply);
        assertEquals(Gfdi.RESPONSE, reply.type);
        assertEquals(Gfdi.DEVICE_INFORMATION, reply.readShort());

        final byte[] watchCaps = GarminCapability.setToBinary(java.util.EnumSet.of(GarminCapability.COURSE_DOWNLOAD, GarminCapability.SYNC));
        session.onMessage(new Gfdi.Writer(Gfdi.CONFIGURATION).writeByte(watchCaps.length).writeBytes(watchCaps).build());
        assertEquals(1, caps.size());
        assertTrue(caps.get(0).contains(GarminCapability.COURSE_DOWNLOAD));
        // ack, our configuration, file types request, sync ready
        assertEquals(6, sent.size());
        assertArrayEquals(Gfdi.supportedFileTypesRequest(), sent.get(4));
        assertArrayEquals(Gfdi.systemEvent(Gfdi.SystemEvent.SYNC_READY, 0), sent.get(5));

        // Time requests are declined, synchronization requests only acknowledged.
        session.onMessage(new Gfdi.Writer(Gfdi.CURRENT_TIME_REQUEST).writeInt(7).build());
        assertArrayEquals(Gfdi.status(Gfdi.CURRENT_TIME_REQUEST, Gfdi.Status.UNSUPPORTED), sent.get(6));
        session.onMessage(hex("0C00AD1302045F3AFE0E2A80"));
        assertEquals("09008813AD1300E14A", PLog.hex(sent.get(7)));
    }
}
