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

import androidx.annotation.NonNull;

/**
 * A GFDI channel to the watch, over multi-link (protocol v2) or the older direct GFDI
 * characteristics (protocol v1).
 */
public interface GfdiLink {

    /** Writes raw bytes to the watch's send characteristic, queued in order. */
    interface GattWriter {
        void write(@NonNull String task, @NonNull byte[] data);
    }

    interface Listener {
        /** The GFDI channel is open and messages can be sent. */
        void onGfdiOpen(@NonNull String description);

        /** One complete, COBS-decoded GFDI message arrived. */
        void onGfdiMessage(@NonNull byte[] message);

        /**
         * The watch refused to open the channel. The reason is the watch's status name, for
         * example {@link MultiLinkV2#REFUSED_IN_USE} when another app holds it.
         */
        void onGfdiClosed(@NonNull String reason);
    }

    /** Starts the link-level handshake. Notifications must already be enabled. */
    void start();

    /** Sends one GFDI message: COBS-encodes it and splits it into writes. */
    void sendGfdi(@NonNull String task, @NonNull byte[] message);

    /** Handles a notification from the receive characteristic. */
    void onNotification(@NonNull byte[] value);

    void setMaxWriteSize(int maxWriteSize);

    /** Politely releases what this app opened on the watch, before disconnecting. */
    void closeAll();

    void onDisconnected();

    @NonNull
    String describe();
}
