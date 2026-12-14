/*  Copyright (C) 2024-2026 Daniele Gobbetti, José Rebelo, Thomas Kuehne
    Copyright (C) 2026 OffGrid Courses contributors

    This file is part of OffGrid Courses. It was ported from Gadgetbridge
    (https://codeberg.org/Freeyourgadget/Gadgetbridge) and modified: Gadgetbridge
    dependencies were removed and the code was trimmed to what this app needs.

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

import androidx.annotation.NonNull;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;

/**
 * Capability bits exchanged in the CONFIGURATION message. The order of the constants is the bit
 * position and must not change.
 */
public enum GarminCapability {

    CONNECT_MOBILE_FIT_LINK,
    GOLF_FIT_LINK,
    VIVOKID_JR_FIT_LINK,
    SYNC,
    DEVICE_INITIATES_SYNC,
    HOST_INITIATED_SYNC_REQUESTS,
    GNCS,
    ADVANCED_MUSIC_CONTROLS,
    FIND_MY_PHONE,
    FIND_MY_WATCH,
    CONNECTIQ_HTTP,
    CONNECTIQ_SETTINGS,
    CONNECTIQ_WATCH_APP_DOWNLOAD,
    CONNECTIQ_WIDGET_DOWNLOAD,
    CONNECTIQ_WATCH_FACE_DOWNLOAD,
    CONNECTIQ_DATA_FIELD_DOWNLOAD,
    CONNECTIQ_APP_MANAGEMENT,
    COURSE_DOWNLOAD,
    WORKOUT_DOWNLOAD,
    GOLF_COURSE_DOWNLOAD,
    DELTA_SOFTWARE_UPDATE_FILES,
    FITPAY,
    LIVETRACK,
    LIVETRACK_AUTO_START,
    LIVETRACK_MESSAGING,
    GROUP_LIVETRACK,
    WEATHER_CONDITIONS,
    WEATHER_ALERTS,
    GPS_EPHEMERIS_DOWNLOAD,
    EXPLICIT_ARCHIVE,
    SWING_SENSOR,
    SWING_SENSOR_REMOTE,
    INCIDENT_DETECTION,
    TRUEUP,
    INSTANT_INPUT,
    SEGMENTS,
    AUDIO_PROMPT_LAP,
    AUDIO_PROMPT_PACE_SPEED,
    AUDIO_PROMPT_HEART_RATE,
    AUDIO_PROMPT_POWER,
    AUDIO_PROMPT_NAVIGATION,
    AUDIO_PROMPT_CADENCE,
    SPORT_GENERIC,
    SPORT_RUNNING,
    SPORT_CYCLING,
    SPORT_TRANSITION,
    SPORT_FITNESS_EQUIPMENT,
    SPORT_SWIMMING,
    STOP_SYNC_AFTER_SOFTWARE_UPDATE,
    CALENDAR,
    WIFI_SETUP,
    SMS_NOTIFICATIONS,
    BASIC_MUSIC_CONTROLS,
    AUDIO_PROMPTS_SPEECH,
    DELTA_SOFTWARE_UPDATES,
    GARMIN_DEVICE_INFO_FILE_TYPE,
    SPORT_PROFILE_SETUP,
    HSA_SUPPORT,
    SPORT_STRENGTH,
    SPORT_CARDIO,
    UNION_PAY,
    IPASS,
    CIQ_AUDIO_CONTENT_PROVIDER,
    UNION_PAY_INTERNATIONAL,
    REQUEST_PAIR_FLOW,
    LOCATION_UPDATE,
    LTE_SUPPORT,
    DEVICE_DRIVEN_LIVETRACK_SUPPORT,
    CUSTOM_CANNED_TEXT_LIST_SUPPORT,
    EXPLORE_SYNC,
    INCIDENT_DETECT_AND_ASSISTANCE,
    CURRENT_TIME_REQUEST_SUPPORT,
    CONTACTS_SUPPORT,
    LAUNCH_REMOTE_CIQ_APP_SUPPORT,
    DEVICE_MESSAGES,
    WAYPOINT_TRANSFER,
    MULTI_LINK_SERVICE,
    OAUTH_CREDENTIALS,
    GOLF_9_PLUS_9,
    ANTI_THEFT_ALARM,
    INREACH,
    EVENT_SHARING,
    HSA_FEATURE_MESSAGE,
    HANDS_CALIBRATION,
    LOCATION_UPDATE_PROVIDER,
    LIVE_TRACK_COURSE_SHARING,
    SIMPLE_SETUP_FEATURE_LIST,
    WIND_DATA_APP_SUPPORT,
    HTTP_RAW_RESOURCE_REQUEST,
    SAMD,
    SYNC_2,
    NAVIGATION_SYNC,
    REALTIME_SETTINGS,
    HAND_CALIBRATION_IMG_DETECT,
    TOYSTORE_MOBILE,
    FEATURE_CAPABILITIES_EXCHANGE,
    DEEP_LINKING,
    GARMIN_CONNECT_SERVER,
    CREDENTIALS_OAUTH2_SUPPORT,
    GENERIC_CREDENTIALS,
    CAPABILITY_100, // supported by Forerunner 170 Music
    CAPABILITY_101, // supported by Forerunner 170 Music
    CAPABILITY_102,
    CAPABILITY_103,
    CAPABILITY_104,
    CAPABILITY_105, // supported by Forerunner 170 Music
    CAPABILITY_106,
    CAPABILITY_107,
    CAPABILITY_108,
    CAPABILITY_109,
    CAPABILITY_110,
    CAPABILITY_111,
    CAPABILITY_112, // supported by Forerunner 170 Music
    CAPABILITY_113,
    CAPABILITY_114,
    CAPABILITY_115, // supported by Forerunner 170 Music
    CAPABILITY_116,
    CAPABILITY_117, // supported by Forerunner 170 Music
    CAPABILITY_118,
    CAPABILITY_119,
    CAPABILITY_120,
    CAPABILITY_121,
    CAPABILITY_122,
    CAPABILITY_123,
    CAPABILITY_124,
    CAPABILITY_125,
    CAPABILITY_126,
    CAPABILITY_127,
    CAPABILITY_128, // supported by Forerunner 170 Music
    ;

    /**
     * What this app tells the watch it supports. For now this is the same set Gadgetbridge sends,
     * because that set is proven to work for course and waypoint uploads alongside Garmin Connect.
     * Requests the app does not handle are logged and left unanswered, as in Gadgetbridge.
     */
    public static final Set<GarminCapability> OUR_CAPABILITIES;

    static {
        final EnumSet<GarminCapability> ours = EnumSet.allOf(GarminCapability.class);
        ours.remove(GPS_EPHEMERIS_DOWNLOAD);
        ours.remove(LIVETRACK);
        ours.remove(LIVETRACK_AUTO_START);
        ours.removeAll(EnumSet.range(CAPABILITY_104, CAPABILITY_111));
        ours.removeAll(EnumSet.range(CAPABILITY_114, CAPABILITY_119));
        // The app has no weather to give. Offering it made the 945 ask for weather every 5 seconds.
        ours.remove(WEATHER_CONDITIONS);
        ours.remove(WEATHER_ALERTS);
        OUR_CAPABILITIES = Collections.unmodifiableSet(ours);
    }

    @NonNull
    public static SortedSet<GarminCapability> setFromBinary(@NonNull final byte[] bytes) {
        final GarminCapability[] values = values();
        final SortedSet<GarminCapability> result = new TreeSet<>();
        int current = 0;
        for (final byte b : bytes) {
            for (int i = 0; i < 8; i++) {
                if ((b & (1 << i)) != 0) {
                    if (current < values.length) {
                        result.add(values[current]);
                    } else {
                        PLog.w("Capability", "Watch reports unknown capability bit " + current);
                    }
                }
                ++current;
            }
        }
        return result;
    }

    @NonNull
    public static byte[] setToBinary(@NonNull final Set<GarminCapability> capabilities) {
        final GarminCapability[] values = values();
        final byte[] result = new byte[(values.length + 7) / 8];
        for (int i = 0; i < values.length; ++i) {
            if (capabilities.contains(values[i])) {
                result[i / 8] |= (byte) (1 << (i % 8));
            }
        }
        return result;
    }
}
