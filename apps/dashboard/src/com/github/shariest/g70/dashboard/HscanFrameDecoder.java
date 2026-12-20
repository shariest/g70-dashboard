package com.github.shariest.g70.dashboard;

/** Exact captured250902 stream framing; never interprets arbitrary bytes as CAN IDs. */
final class HscanFrameDecoder {
    interface Sink { void record(int function, byte[] data, long receivedAt); }
    private static final int[] HEADER = {255, 11, 142, 1, 139, 199, 1, 0};
    private final byte[] frame = new byte[264];
    private final Sink sink;
    private final boolean g70;
    private int used;
    HscanFrameDecoder(Sink sink) { this(sink, false); }
    /** g70: the Genesis G70 function codes (Telemetry.hscanG70) instead of the Veloster N ones. */
    HscanFrameDecoder(Sink sink, boolean g70) { this.sink = sink; this.g70 = g70; }
    void reset() { used = 0; }

    void accept(byte[] data, int offset, int length, long receivedAt) {
        if (offset < 0 || length < 0 || offset > data.length - length) throw new IndexOutOfBoundsException();
        for (int i = offset; i < offset + length; i++) {
            frame[used++] = data[i];
            while (used > 0 && !prefix()) discardFirst();
            if (used != frame.length) continue;
            int checksum = 0;
            for (byte b : frame) checksum ^= b & 255;
            if (checksum == 0) {
                batch(receivedAt);
                used = 0;
            } else {
                discardFirst();
                while (used > 0 && !prefix()) discardFirst();
            }
        }
    }

    private boolean prefix() {
        for (int i = 0; i < Math.min(used, HEADER.length); i++)
            if ((frame[i] & 255) != HEADER[i]) return false;
        return true;
    }
    private void discardFirst() { used--; System.arraycopy(frame, 1, frame, 0, used); }

    private void batch(long receivedAt) {
        if ((frame[8] & 255) != 0xc7) return;
        int count = (frame[9] & 255) | ((frame[10] & 255) << 8);
        if (count > 84) return;
        int offset = 11;
        // Validate the complete batch before publishing any values.
        for (int i = 0; i < count; i++) {
            if (offset + 2 > 263) return;
            int size = frame[offset + 1] & 255;
            if (size < 1 || size > 8 || offset + 2 + size > 263) return;
            offset += 2 + size;
        }
        for (int i = offset; i < 263; i++) if (frame[i] != 0) return;
        offset = 11;
        for (int i = 0; i < count; i++) {
            int function = frame[offset++] & 255, size = frame[offset++] & 255;
            if (g70 ? ((function == 0x0b || function == 0x0c || function == 0x0d || function == 0x0e || function == 0x10 || function == 0x13 || function == 0x15
                    || function == 0x16 || function == 0x1c || function == 0x1e) && size == 8) || (function == 0x18 && size == 5)
                    || (function == 0x1f && size == 6)
                    || com.github.shariest.g70.vehicle.Telemetry.g70Body(function)
                : ((function == 7 || function == 0x23 || function == 0x5a || function == 0x6e) && size == 8)
                || (function == 0x53 && size == 5)) {
                byte[] value = new byte[size]; System.arraycopy(frame, offset, value, 0, size);
                sink.record(function, value, receivedAt);
            }
            offset += size;
        }
    }
}
