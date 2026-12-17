package com.github.shariest.g70.capture;

import java.io.IOException;
import java.io.OutputStream;
import java.io.Writer;

/** Writes the car's raw hscan_mux bytes unchanged (same format as the Probe's g70_hscan.bin)
 * plus a text index that ties byte offsets to phone wall-clock time, so captures line up with
 * OBD app logs. Index lines: "start|t|mark|end <epoch ms> <byte offset>"; "t" at most once a second. */
public final class CaptureLog {
    private final OutputStream data;
    private final Writer index;
    private long offset, lastTick;

    public CaptureLog(OutputStream data, Writer index, long now) throws IOException {
        this.data = data; this.index = index; lastTick = now;
        index.write("# G70 capture index v1: <kind> <epoch ms> <byte offset in the .bin>\n");
        line("start", now);
    }

    public synchronized void write(byte[] bytes, int n, long now) throws IOException {
        data.write(bytes, 0, n);
        offset += n;
        if (now - lastTick >= 1000) { lastTick = now; line("t", now); }
    }

    public synchronized void mark(long now) throws IOException { line("mark", now); }

    public synchronized long bytes() { return offset; }

    public synchronized void close(long now) throws IOException {
        try { line("end", now); data.flush(); }
        finally {
            try { data.close(); } finally { index.close(); }
        }
    }

    private void line(String kind, long now) throws IOException {
        index.write(kind + " " + now + " " + offset + "\n");
        index.flush(); // A killed app keeps the index up to the last line.
    }
}
