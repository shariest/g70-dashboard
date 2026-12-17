import com.github.shariest.g70.dashboard.LayoutUpload;
import java.io.ByteArrayInputStream;
import java.io.IOException;

public class LayoutUploadTest {
    static int checks;
    static void check(boolean ok, String message) { checks++; if (!ok) throw new AssertionError(message); }
    static String read(String wire, int max) throws IOException { return LayoutUpload.read(new ByteArrayInputStream(wire.getBytes("UTF-8")), max); }
    static void rejects(String wire, String expected) throws IOException {
        try { read(wire, 64); } catch (IOException e) { check(e.getMessage().contains(expected), wire + " -> " + e.getMessage()); return; }
        throw new AssertionError("accepted: " + wire);
    }

    public static void main(String[] args) throws Exception {
        check("g70-dashboard 1\n".equals(read("G70-DASHBOARD 16\ng70-dashboard 1\ntrailing bytes stay unread", 64)), "exactly the announced bytes");
        check("한글".equals(read("G70-DASHBOARD 6\n한글", 64)), "length counts UTF-8 bytes");
        rejects("", "closed before the header");
        rejects("HELLO 5\nabcde", "not a dashboard upload");
        rejects("G70-DASHBOARD five\nabcde", "bad length");
        rejects("G70-DASHBOARD 0\n", "length must be 1..64");
        rejects("G70-DASHBOARD 65\n", "length must be 1..64");            // the size cap applies before reading the body
        rejects("G70-DASHBOARD 10\nshort", "closed after 5 of 10 bytes");   // a truncated upload is never returned
        rejects("G70-DASHBOARD 000000000000000000000000000000001\nx", "header too long");
        System.out.println("PASS " + checks + " layout upload checks");
    }
}
