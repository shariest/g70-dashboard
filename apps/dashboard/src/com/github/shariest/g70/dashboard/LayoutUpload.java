package com.github.shariest.g70.dashboard;

import java.io.IOException;
import java.io.InputStream;

/** Wire format of a CUSTOM dashboard upload: "G70-DASHBOARD <bytes>\n" followed by that many UTF-8 bytes.
 * The car answers "OK\n" or "ERR <reason>\n". Length-prefixed so a truncated upload is never stored. */
public final class LayoutUpload {
    public static final String MAGIC = "G70-DASHBOARD ";
    private LayoutUpload() { }

    /** @throws IOException when the header is wrong, the length is outside 1..maxBytes or the stream ends early */
    public static String read(InputStream in, int maxBytes) throws IOException {
        StringBuilder header = new StringBuilder();
        while (true) {
            int b = in.read();
            if (b < 0) throw new IOException("closed before the header");
            if (b == '\n') break;
            if (header.length() == 32) throw new IOException("header too long");
            header.append((char) b);
        }
        String line = header.toString();
        if (!line.startsWith(MAGIC)) throw new IOException("not a dashboard upload");
        int length;
        try { length = Integer.parseInt(line.substring(MAGIC.length()).trim()); }
        catch (NumberFormatException bad) { throw new IOException("bad length"); }
        if (length < 1 || length > maxBytes) throw new IOException("length must be 1.." + maxBytes);
        byte[] body = new byte[length];
        int got = 0;
        while (got < length) {
            int n = in.read(body, got, length - got);
            if (n < 0) throw new IOException("closed after " + got + " of " + length + " bytes");
            got += n;
        }
        return new String(body, "UTF-8");
    }
}
