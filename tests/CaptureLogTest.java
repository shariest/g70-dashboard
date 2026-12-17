import com.github.shariest.g70.capture.CaptureLog;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.StringWriter;

public class CaptureLogTest {
    static int checks;
    static void check(boolean ok, String message) { checks++; if (!ok) throw new AssertionError(message); }

    public static void main(String[] args) throws Exception {
        final boolean[] closed = {false, false};
        ByteArrayOutputStream data = new ByteArrayOutputStream() { public void close() { closed[0] = true; } };
        StringWriter index = new StringWriter() { public void close() throws IOException { closed[1] = true; } };
        CaptureLog log = new CaptureLog(data, index, 1000);
        log.write("abc".getBytes("US-ASCII"), 3, 1500);   // under a second: no tick
        log.write("defg".getBytes("US-ASCII"), 2, 2000);  // only n bytes are kept; tick at 2000
        log.mark(2100);
        log.write(new byte[] {1}, 1, 2500);
        log.write(new byte[] {2}, 1, 3100);
        check(log.bytes() == 7, "byte count");
        log.close(3200);
        check(java.util.Arrays.equals(data.toByteArray(), new byte[] {'a', 'b', 'c', 'd', 'e', 1, 2}), "raw bytes unchanged");
        String[] lines = index.toString().split("\n");
        check(lines[0].startsWith("# G70 capture index v1"), "header");
        String body = String.join("|", java.util.Arrays.copyOfRange(lines, 1, lines.length));
        check("start 1000 0|t 2000 5|mark 2100 5|t 3100 7|end 3200 7".equals(body), "index lines, got " + body);
        check(closed[0] && closed[1], "both outputs closed");
        System.out.println("PASS " + checks + " capture log checks");
    }
}
