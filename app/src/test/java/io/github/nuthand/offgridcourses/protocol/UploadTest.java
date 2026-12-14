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
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import io.github.nuthand.offgridcourses.fit.CourseFile;
import io.github.nuthand.offgridcourses.fit.TestCourse;

/**
 * Replays the course upload a Forerunner 945 accepted from Gadgetbridge: the watch's replies go
 * in, and this app's messages must equal what Gadgetbridge sent.
 */
public class UploadTest {
    private static byte[] hex(final String s) {
        return ProtocolTest.hex(s);
    }

    private static final String GB_CREATE = "1C008D1312020000800600000000FFFF0000F240A73EA7E9AB4E4060";
    private static final String GB_UPLOAD_REQUEST = "12008B13FBFF120200000000000000001087";
    private static final String GB_DATA_1 = "90018C13009891000000000E107D52020200002E464954B72E40000100000700010001028402028404048603048C050284080D0700060001FFFE457BF27C00000001000147616467657462726964676500410001003101000284010001420001001F02040100051207020054657374206C616B65736964652072756E0043000100130D030485040485050485060485FD0486FE0284020486190100090486150284160284070486080486032175A6E105E88F712176115205E9D208457BF27C0000457BF27C000000E65B0000000000066C8800066C88440001001504FD048600010004010201010004457BF27C000000450001001404FD048600048501048505048605457BF27C2175A6E105E88F710000000005457BF2962175AAA705E8A57C00000E7905457BF2B52175B0FE05E8BDA000001EF105457BF2D22175B7D705E8D45E00002EC505457BF2F22175BCEC05E8EF2A0000407B05457BF3102175C4C005E905E8000050B305457BF32C2175CDBF05E91A820000604405457BF34D2175D50405E934EE0000726805457BF3CDD7";
    private static final String GB_DATA_2 = "9C008C13000000830100006C2175DA7805E94E780000837205457BF38A2175E38205E9648F000093D805457BF3A52175ED8705E976980000A2A505457BF3C62175F5C705E98F7B0000B44305457BF3E62175FC2905E9A9590000C5C605457BF403217606F905E9BC8C0000D59E05457BF4212176115205E9D2080000E65B440001001504FD048600010004010201010004457BF4210000094EC2D058";
    private static final String GB_SYNC_COMPLETE = "0800A6130000D205";

    private static final String WATCH_CREATE_OK = "100088138D130000FBFF8006FAFF2C69";
    private static final String WATCH_UPLOAD_OK = "150088138B1300000000000012020000000000494F";
    private static final String WATCH_DATA_OK_1 = "0E0088138C13000083010000E455";
    private static final String WATCH_DATA_OK_2 = "0E0088138C1300001202000038A9";

    @Test
    public void createFileMatchesGadgetbridge() {
        assertEquals(GB_CREATE, PLog.hex(FileUpload.createFileMessage(0x212, 128, 6, 0x4EABE9A73EA740F2L)));
    }

    @Test
    public void replaysGadgetbridgeCourseUpload() {
        final List<byte[]> sent = new ArrayList<>();
        final GfdiLink link = new GfdiLink() {
            @Override public void start() { }
            @Override public void sendGfdi(final String task, final byte[] message) { sent.add(message); }
            @Override public void onNotification(final byte[] value) { }
            @Override public void setMaxWriteSize(final int maxWriteSize) { }
            @Override public void closeAll() { }
            @Override public void onDisconnected() { }
            @Override public String describe() { return "fake"; }
        };
        final WatchSession session = new WatchSession(link, new WatchSession.Listener() {
            @Override public void onDeviceInfo(final WatchSession.DeviceInfo i) { }
            @Override public void onCapabilities(final java.util.SortedSet<GarminCapability> c) { }
            @Override public void onSupportedFileTypes(final List<WatchSession.FileTypeEntry> f) { }
        }, "Phone", "maker", "device");

        // The 945's device information: max packet size 400.
        session.onMessage(new Gfdi.Writer(Gfdi.DEVICE_INFORMATION)
                .writeShort(150).writeShort(3113).writeInt(1).writeShort(1370).writeShort(400)
                .writeString("Forerunner 945").writeString("Forerunner").writeString("945").build());
        sent.clear();

        final byte[] course = CourseFile.build("Test lakeside run", "Gadgetbridge", TestCourse.points(1165750908L));
        final boolean[] done = new boolean[1];
        final String[] error = new String[1];
        assertTrue(session.startUpload(course, 128, 6, new FileUpload.Listener() {
            @Override public void onProgress(final int sentBytes, final int totalBytes) { }
            @Override public void onFinished(final boolean success, final String e) { done[0] = success; error[0] = e; }
        }));
        final byte[] create = sent.get(0);
        assertEquals(GB_CREATE.substring(0, 36), PLog.hex(create).substring(0, 36)); // all but the random id and CRC

        session.onMessage(hex(WATCH_CREATE_OK));
        assertEquals(GB_UPLOAD_REQUEST, PLog.hex(sent.get(1)));

        session.onMessage(hex(WATCH_UPLOAD_OK));
        assertEquals(GB_DATA_1, PLog.hex(sent.get(2)));

        session.onMessage(hex(WATCH_DATA_OK_1));
        assertEquals(GB_DATA_2, PLog.hex(sent.get(3)));

        session.onMessage(hex(WATCH_DATA_OK_2));
        assertEquals(GB_SYNC_COMPLETE, PLog.hex(sent.get(4)));
        assertTrue(done[0]);
        assertNull(error[0]);
    }

    @Test
    public void reportsWatchRefusal() {
        final List<String> errors = new ArrayList<>();
        final FileUpload upload = new FileUpload(new byte[100], 128, 6, 400, (t, m) -> { }, new FileUpload.Listener() {
            @Override public void onProgress(final int s, final int t) { }
            @Override public void onFinished(final boolean success, final String e) { errors.add(e); }
        });
        upload.start();
        // ACK, create status NO_SPACE
        final Gfdi.Message reply = Gfdi.Message.parse(new Gfdi.Writer(Gfdi.RESPONSE)
                .writeShort(Gfdi.CREATE_FILE).writeByte(0).writeByte(2).writeShort(0).writeByte(128).writeByte(6).writeShort(0).build());
        reply.readShort();
        upload.onResponse(Gfdi.CREATE_FILE, Gfdi.Status.fromCode(reply.readByte()), reply);
        assertEquals("CREATE_FILE NO_SPACE", errors.get(0));
        assertTrue(upload.isFinished());
    }

    @Test
    public void acknowledgesProtobufRequests() {
        // Request id 0x5BE9 at offset 0, as the 945 sent every 8 seconds.
        assertArrayEquals(
                new Gfdi.Writer(Gfdi.RESPONSE).writeShort(5043).writeByte(0).writeShort(0x5BE9).writeInt(0).writeByte(0).writeByte(0).build(),
                WatchSession.protobufAck(Gfdi.PROTOBUF_REQUEST, 0x5BE9, 0));
    }
}
