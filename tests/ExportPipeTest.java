import com.github.shariest.g70.dashboard.ExportPipe;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;

public class ExportPipeTest {
    static int checks;
    static void check(boolean ok, String message) { checks++; if (!ok) throw new AssertionError(message); }

    static Thread drain(final ExportPipe pipe, final OutputStream out) {
        Thread t = new Thread(new Runnable() { public void run() { pipe.drainTo(out); } });
        t.start(); return t;
    }

    public static void main(String[] args) throws Exception {
        // Order is kept and the caller may reuse its buffer right after offer().
        ExportPipe pipe = new ExportPipe(8);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Thread t = drain(pipe, out);
        byte[] buffer = "abc-".getBytes("US-ASCII");
        pipe.offer(buffer, 3); buffer[0] = 'x'; pipe.offer(buffer, 4);
        for (int i = 0; i < 200 && out.size() < 7; i++) Thread.sleep(5);
        pipe.close(); t.join(1000);
        check("abcxbc-".equals(out.toString("US-ASCII")), "in-order copy, got " + out);
        check(!t.isAlive() && !pipe.offer(buffer, 1), "close ends the drain and refuses new data");

        // A stalled sink never blocks the reader: the oldest chunks go first.
        pipe = new ExportPipe(2);
        long start = System.nanoTime();
        for (int i = 0; i < 5; i++) check(pipe.offer(new byte[] {(byte) ('0' + i)}, 1), "offer while sink absent");
        check(System.nanoTime() - start < 500_000_000L && pipe.dropped() == 3, "non-blocking drop-oldest");
        out = new ByteArrayOutputStream(); t = drain(pipe, out);
        for (int i = 0; i < 200 && out.size() < 2; i++) Thread.sleep(5);
        pipe.close(); t.join(1000);
        check("34".equals(out.toString("US-ASCII")), "newest chunks kept, got " + out);

        // A failing sink (phone gone) closes the pipe so the reader stops.
        pipe = new ExportPipe(4);
        t = drain(pipe, new OutputStream() { public void write(int b) throws IOException { throw new IOException("gone"); } });
        pipe.offer(new byte[] {1}, 1); t.join(1000);
        check(!pipe.isOpen() && !t.isAlive(), "sink failure closes the pipe");
        System.out.println("PASS " + checks + " export pipe checks");
    }
}
