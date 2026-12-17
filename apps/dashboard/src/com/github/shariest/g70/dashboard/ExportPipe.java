package com.github.shariest.g70.dashboard;

import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayDeque;
import java.util.Arrays;

/** Bounded hand-off from the hscan_mux reader to a slow sink. The reader never waits:
 * when the sink falls behind, the oldest chunk is dropped (frame parsers resync on the header). */
public final class ExportPipe {
    private final ArrayDeque<byte[]> queue = new ArrayDeque<byte[]>();
    private final int capacity;
    private boolean open = true;
    private long dropped;

    public ExportPipe(int capacity) { this.capacity = capacity; }

    /** Copies n bytes and returns at once; false after close. */
    public boolean offer(byte[] bytes, int n) {
        byte[] copy = Arrays.copyOf(bytes, n);
        synchronized (queue) {
            if (!open) return false;
            if (queue.size() == capacity) { queue.removeFirst(); dropped++; }
            queue.addLast(copy);
            queue.notifyAll();
            return true;
        }
    }

    /** Writes chunks in order until close or a sink failure, then closes the pipe. */
    public void drainTo(OutputStream out) {
        try {
            while (true) {
                byte[] chunk;
                synchronized (queue) {
                    while (open && queue.isEmpty()) queue.wait();
                    if (!open) return;
                    chunk = queue.removeFirst();
                }
                out.write(chunk);
                out.flush();
            }
        } catch (IOException gone) {
            // The client left; the caller sees isOpen() == false.
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        } finally { close(); }
    }

    public void close() { synchronized (queue) { open = false; queue.clear(); queue.notifyAll(); } }
    public boolean isOpen() { synchronized (queue) { return open; } }
    public long dropped() { synchronized (queue) { return dropped; } }
}
