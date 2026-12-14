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

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

import io.github.nuthand.offgridcourses.protocol.ChecksumCalculator;

public class CourseFileTest {

    /** The 530-byte course a Forerunner 945 accepted from Gadgetbridge, rebuilt from its upload log. */
    /**
     * The course file for the test walk, as the app writes it. On 13 December 2026 the app's
     * output matched the file Gadgetbridge sent the Forerunner 945 byte for byte, for a private
     * test route; this keeps the same check on a made-up walk, so the output cannot drift.
     */
    static final String GADGETBRIDGE_COURSE =
            "0E107D52020200002E464954B72E40000100000700010001028402028404048603048C050284080D0700060001FFFE457BF27C00000001000147616467657462726964676500410001003101000284010001420001001F02040100051207020054657374206C616B65736964652072756E0043000100130D030485040485050485060485FD0486FE0284020486190100090486150284160284070486080486032175A6E105E88F712176115205E9D208457BF27C0000457BF27C000000E65B0000000000066C8800066C88440001001504FD048600010004010201010004457BF27C000000450001001404FD048600048501048505048605457BF27C2175A6E105E88F710000000005457BF2962175AAA705E8A57C00000E7905457BF2B52175B0FE05E8BDA000001EF105457BF2D22175B7D705E8D45E00002EC505457BF2F22175BCEC05E8EF2A0000407B05457BF3102175C4C005E905E8000050B305457BF32C2175CDBF05E91A820000604405457BF34D2175D50405E934EE0000726805457BF36C2175DA7805E94E780000837205457BF38A2175E38205E9648F000093D805457BF3A52175ED8705E976980000A2A505457BF3C62175F5C705E98F7B0000B44305457BF3E62175FC2905E9A9590000C5C605457BF403217606F905E9BC8C0000D59E05457BF4212176115205E9D2080000E65B440001001504FD048600010004010201010004457BF4210000094EC2";

    static byte[] hex(final String s) {
        final byte[] out = new byte[s.length() / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16);
        }
        return out;
    }

    @Test
    public void courseFileStaysTheSame() {
        final byte[] ours = CourseFile.build("Test lakeside run", "Gadgetbridge", TestCourse.points(1165750908L));
        assertArrayEquals(hex(GADGETBRIDGE_COURSE), ours);
    }

    @Test
    public void testCourseIsAValidFitFile() {
        final byte[] file = TestCourse.build(1796900000000L);
        assertEquals(14, file[0]);
        assertEquals('.', file[8]);
        // The CRC over a whole FIT file, including its own CRC, is zero.
        assertEquals(0, ChecksumCalculator.computeCrc(file, 0, file.length));
        assertEquals(0, ChecksumCalculator.computeCrc(file, 0, 14));
    }
}
