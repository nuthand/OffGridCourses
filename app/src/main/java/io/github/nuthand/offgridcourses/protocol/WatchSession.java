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
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.SortedSet;

/**
 * The GFDI conversation with the watch after the link is open: answers the watch's device
 * information and configuration messages, asks which file types it accepts, and acknowledges
 * routine messages without acting on them. Follows the order of Gadgetbridge's GarminSupport,
 * minus everything this app does not do (time sync, settings, notifications, weather, downloads).
 * This app never downloads or archives files on the watch, so Garmin Connect's data is untouched.
 */
public final class WatchSession {
    private static final String TAG = "Session";

    /** Values Gadgetbridge sends about itself in the device information reply. */
    private static final int OUR_PROTOCOL_VERSION = 150;
    private static final int OUR_PRODUCT_NUMBER = -1;
    private static final int OUR_UNIT_NUMBER = -1;
    private static final int OUR_SOFTWARE_VERSION = 7791;
    private static final int OUR_MAX_PACKET_SIZE = -1;

    public static final class DeviceInfo {
        public final int protocolVersion;
        public final int productNumber;
        @NonNull public final String unitNumber;
        @NonNull public final String softwareVersion;
        public final int maxPacketSize;
        @NonNull public final String bluetoothName;
        @NonNull public final String deviceName;
        @NonNull public final String deviceModel;

        DeviceInfo(final int protocolVersion, final int productNumber, @NonNull final String unitNumber,
                   @NonNull final String softwareVersion, final int maxPacketSize, @NonNull final String bluetoothName,
                   @NonNull final String deviceName, @NonNull final String deviceModel) {
            this.protocolVersion = protocolVersion;
            this.productNumber = productNumber;
            this.unitNumber = unitNumber;
            this.softwareVersion = softwareVersion;
            this.maxPacketSize = maxPacketSize;
            this.bluetoothName = bluetoothName;
            this.deviceName = deviceName;
            this.deviceModel = deviceModel;
        }
    }

    /** One file type the watch accepts, as [data type, sub type, Garmin's own name]. */
    public static final class FileTypeEntry {
        public static final int FIT = 128;
        public static final int FIT_COURSE = 6;
        public static final int FIT_LOCATION = 8;

        public final int dataType;
        public final int subType;
        @NonNull public final String name;

        FileTypeEntry(final int dataType, final int subType, @NonNull final String name) {
            this.dataType = dataType;
            this.subType = subType;
            this.name = name;
        }

        public boolean isCourse() {
            return dataType == FIT && subType == FIT_COURSE;
        }

        public boolean isLocation() {
            return dataType == FIT && subType == FIT_LOCATION;
        }

        @NonNull
        @Override
        public String toString() {
            return dataType + "/" + subType + " " + name;
        }
    }

    public interface Listener {
        void onDeviceInfo(@NonNull DeviceInfo info);

        void onCapabilities(@NonNull SortedSet<GarminCapability> capabilities);

        void onSupportedFileTypes(@NonNull List<FileTypeEntry> fileTypes);
    }

    private final GfdiLink link;
    private final Listener listener;
    private final String hostName;
    private final String hostManufacturer;
    private final String hostDevice;

    @Nullable
    private DeviceInfo deviceInfo;

    /** Gadgetbridge's default until the watch reports its own. */
    private int maxPacketSize = 375;

    @Nullable
    private FileUpload upload;

    /**
     * @param hostName         the phone's Bluetooth name, sent as Gadgetbridge and Garmin Connect do
     * @param hostManufacturer Build.MANUFACTURER
     * @param hostDevice       Build.DEVICE
     */
    public WatchSession(@NonNull final GfdiLink link, @NonNull final Listener listener,
                        @NonNull final String hostName, @NonNull final String hostManufacturer,
                        @NonNull final String hostDevice) {
        this.link = link;
        this.listener = listener;
        this.hostName = hostName;
        this.hostManufacturer = hostManufacturer;
        this.hostDevice = hostDevice;
    }

    @Nullable
    public DeviceInfo getDeviceInfo() {
        return deviceInfo;
    }

    /**
     * Starts uploading a file. Returns false if another upload is still running.
     * Courses are FIT data type 128, sub type 6; locations (waypoints) 128/8.
     */
    public boolean startUpload(@NonNull final byte[] file, final int dataType, final int subType,
                               @NonNull final FileUpload.Listener listener) {
        if (upload != null && !upload.isFinished()) {
            return false;
        }
        upload = new FileUpload(file, dataType, subType, maxPacketSize, this::send, listener);
        upload.start();
        return true;
    }

    /** Ends a running upload, for example when the connection drops. */
    public void abortUpload(@NonNull final String reason) {
        if (upload != null) {
            upload.abort(reason);
            upload = null;
        }
    }

    private void send(final String task, final byte[] message) {
        PLog.d(TAG, "OUT " + task + ": " + PLog.hex(message));
        link.sendGfdi(task, message);
    }

    /** Handles one decoded GFDI message from the watch. */
    public void onMessage(@NonNull final byte[] data) {
        final Gfdi.Message message = Gfdi.Message.parse(data);
        if (message == null) {
            return;
        }
        PLog.d(TAG, "IN " + Gfdi.typeName(message.type) + ": " + PLog.hex(data));
        try {
            switch (message.type) {
                case Gfdi.RESPONSE:
                    onResponse(message);
                    break;
                case Gfdi.DEVICE_INFORMATION:
                    onDeviceInformation(message);
                    break;
                case Gfdi.CONFIGURATION:
                    onConfiguration(message);
                    break;
                case Gfdi.CURRENT_TIME_REQUEST:
                    // Garmin Connect keeps the watch's time; this app stays out of it, like
                    // Gadgetbridge with time sync switched off.
                    send("time request: unsupported", Gfdi.status(message.type, Gfdi.Status.UNSUPPORTED));
                    break;
                case Gfdi.AUTH_NEGOTIATION:
                    onAuthNegotiation(message);
                    break;
                case Gfdi.PROTOBUF_REQUEST:
                    onProtobufRequest(message);
                    break;
                case Gfdi.SYNCHRONIZATION:
                case Gfdi.WEATHER_REQUEST:
                case Gfdi.BATTERY_STATUS:
                case Gfdi.FILE_AVAILABLE:
                    // Routine messages: acknowledge, do nothing. No downloads, no archiving.
                    send("ack " + Gfdi.typeName(message.type), Gfdi.status(message.type, Gfdi.Status.ACK));
                    break;
                default:
                    PLog.i(TAG, "Not handled: " + Gfdi.typeName(message.type));
                    break;
            }
        } catch (final RuntimeException e) {
            PLog.e(TAG, "Failed to handle " + Gfdi.typeName(message.type) + ": " + e + " in " + PLog.hex(data));
        }
    }

    private void onResponse(final Gfdi.Message message) {
        final int originalType = message.readShort();
        final Gfdi.Status status = Gfdi.Status.fromCode(message.readByte());
        final FileUpload current = upload;
        if (current != null && current.handles(originalType)) {
            current.onResponse(originalType, status, message);
            if (current.isFinished() && upload == current) {
                upload = null;
            }
            return;
        }
        if (originalType == Gfdi.SUPPORTED_FILE_TYPES_REQUEST && status == Gfdi.Status.ACK) {
            final int count = message.readByte();
            final List<FileTypeEntry> types = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                final int dataType = message.readByte();
                final int subType = message.readByte();
                final String name = message.readString();
                types.add(new FileTypeEntry(dataType, subType, name));
            }
            PLog.i(TAG, "Watch accepts file types: " + types);
            listener.onSupportedFileTypes(Collections.unmodifiableList(types));
            return;
        }
        if (status == Gfdi.Status.ACK) {
            PLog.d(TAG, "ACK for " + Gfdi.typeName(originalType));
        } else {
            PLog.w(TAG, status + " for " + Gfdi.typeName(originalType));
        }
    }

    private void onDeviceInformation(final Gfdi.Message message) {
        final int protocolVersion = message.readShort();
        final int productNumber = message.readShort();
        final String unitNumber = Long.toString(message.readInt() & 0xFFFFFFFFL);
        final int softwareVersion = message.readShort();
        final int maxPacketSize = message.readShort();
        final String bluetoothName = message.readString();
        final String deviceName = message.readString();
        final String deviceModel = message.readString();
        // Optional trailing MAC addresses and flags are not needed here.

        final DeviceInfo info = new DeviceInfo(
                protocolVersion,
                productNumber,
                unitNumber,
                String.format(Locale.ROOT, "%d.%02d", softwareVersion / 100, softwareVersion % 100),
                maxPacketSize,
                bluetoothName,
                deviceName,
                deviceModel
        );
        deviceInfo = info;
        if (maxPacketSize > 0) {
            this.maxPacketSize = maxPacketSize;
        }
        PLog.i(TAG, "Device information: protocol " + protocolVersion + ", product " + productNumber
                + ", software " + info.softwareVersion + ", max packet " + maxPacketSize
                + ", name " + deviceName + ", model " + deviceModel);

        // Gadgetbridge sends a plain ACK first, then the full reply.
        send("device information: ack", Gfdi.status(message.type, Gfdi.Status.ACK));
        send("device information: reply", deviceInformationReply(protocolVersion));
        listener.onDeviceInfo(info);
    }

    @NonNull
    byte[] deviceInformationReply(final int watchProtocolVersion) {
        final int protocolFlags = watchProtocolVersion / 100 == 1 ? 1 : 0;
        return new Gfdi.Writer(Gfdi.RESPONSE)
                .writeShort(Gfdi.DEVICE_INFORMATION)
                .writeByte(Gfdi.Status.ACK.ordinal())
                .writeShort(OUR_PROTOCOL_VERSION)
                .writeShort(OUR_PRODUCT_NUMBER)
                .writeInt(OUR_UNIT_NUMBER)
                .writeShort(OUR_SOFTWARE_VERSION)
                .writeShort(OUR_MAX_PACKET_SIZE)
                .writeString(hostName)
                .writeString(hostManufacturer)
                .writeString(hostDevice)
                .writeByte(protocolFlags)
                .build();
    }

    private void onConfiguration(final Gfdi.Message message) {
        final int length = message.readByte();
        final SortedSet<GarminCapability> capabilities = GarminCapability.setFromBinary(message.readBytes(length));
        PLog.i(TAG, "Watch capabilities (" + capabilities.size() + "): " + capabilities);

        send("configuration: ack", Gfdi.status(message.type, Gfdi.Status.ACK));
        send("configuration: ours", configurationMessage(GarminCapability.OUR_CAPABILITIES));
        // From Gadgetbridge's completeInitialization, only the parts this app needs.
        send("request supported file types", Gfdi.supportedFileTypesRequest());
        send("sync ready", Gfdi.systemEvent(Gfdi.SystemEvent.SYNC_READY, 0));
        listener.onCapabilities(capabilities);
    }

    @NonNull
    static byte[] configurationMessage(@NonNull final Set<GarminCapability> capabilities) {
        final byte[] bits = GarminCapability.setToBinary(capabilities);
        return new Gfdi.Writer(Gfdi.CONFIGURATION).writeByte(bits.length).writeBytes(bits).build();
    }

    /**
     * The watch asks the phone things through protobuf requests (settings, calendar and the like)
     * and repeats them every few seconds until they are acknowledged. This app acknowledges them
     * as Gadgetbridge does (kept, no error) without answering their content.
     */
    private void onProtobufRequest(final Gfdi.Message message) {
        final int requestId = message.readShort();
        final int dataOffset = message.readInt();
        send("protobuf request " + requestId + ": ack", protobufAck(Gfdi.PROTOBUF_REQUEST, requestId, dataOffset));
    }

    @NonNull
    static byte[] protobufAck(final int type, final int requestId, final int dataOffset) {
        return new Gfdi.Writer(Gfdi.RESPONSE)
                .writeShort(type)
                .writeByte(Gfdi.Status.ACK.ordinal())
                .writeShort(requestId)
                .writeInt(dataOffset)
                .writeByte(0) // chunk status: KEPT
                .writeByte(0) // status code: NO_ERROR
                .build();
    }

    private void onAuthNegotiation(final Gfdi.Message message) {
        final int unknown = message.readByte();
        final int flags = message.readInt();
        PLog.i(TAG, "Auth negotiation: unknown=" + unknown + ", flags=" + flags);
        // Gadgetbridge answers GUESS_OK and echoes the values.
        send("auth negotiation: reply", new Gfdi.Writer(Gfdi.RESPONSE)
                .writeShort(Gfdi.AUTH_NEGOTIATION)
                .writeByte(Gfdi.Status.ACK.ordinal())
                .writeByte(0) // GUESS_OK
                .writeByte(unknown)
                .writeInt(flags)
                .build());
    }
}
