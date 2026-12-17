import com.github.shariest.g70.vehicle.CustomLayout;

public class CustomLayoutTest {
    static int checks;
    static void check(boolean ok, String message) { checks++; if (!ok) throw new AssertionError(message); }
    static void rejects(String body, String expected) {
        try { CustomLayout.parse("g70-dashboard 1\n" + body); }
        catch (IllegalArgumentException e) { check(e.getMessage().contains(expected), "\"" + body + "\" -> " + e.getMessage() + " (wanted " + expected + ")"); return; }
        throw new AssertionError("accepted: " + body);
    }

    public static void main(String[] args) {
        CustomLayout layout = CustomLayout.parse("# phone upload\r\ng70-dashboard 1\r\n\r\n"
            + "panel x=14 y=62 w=250 h=250\n"
            + "text x=400 y=238 size=12 color=dim align=center text=RPM x=1 stays text\n"
            + "value x=400 y=212 size=46 signal=0 bold=1\n"
            + "bar x=30 y=372 w=240 h=14 signal=9 min=0 max=100 dir=up color=#ff8000\n"
            + "arc cx=400 cy=200 r=120 width=20 signal=0 segments=48\n");
        check(layout.items.size() == 5, "five items");
        CustomLayout.Item text = layout.items.get(1), value = layout.items.get(2), bar = layout.items.get(3), arc = layout.items.get(4);
        check(text.type == CustomLayout.TEXT && text.text.equals("RPM x=1 stays text") && text.align == 1, "text takes the rest of the line");
        check(value.signal == 0 && value.bold && value.color == CustomLayout.AUTO && value.dp == -1, "reading defaults to colour by meaning");
        check(bar.up && bar.range && bar.max == 100 && bar.color == 0xffff8000, "bar options and hex colour");
        check(arc.x == 400 && arc.r == 120 && arc.w == 20 && arc.segments == 48 && arc.start == 150 && arc.sweep == 240, "arc defaults");
        try { layout.items.add(value); throw new AssertionError("items are mutable"); } catch (UnsupportedOperationException expected) { checks++; }

        for (String missing : new String[] {null, "", "panel x=0 y=60 w=10 h=10\n", "g70-dashboard 2\npanel x=0 y=60 w=10 h=10\n", "g70-dashboard 1\n# only a comment\n"}) {
            try { CustomLayout.parse(missing); throw new AssertionError("accepted: " + missing); } catch (IllegalArgumentException expected) { checks++; }
        }
        rejects("button x=1 y=60\n", "line 2: unknown item");
        rejects("panel x=0 y=60 w=10\n", "needs h=");
        rejects("panel x=0 y=10 w=10 h=10\n", "y must be 52..480");          // never under the tab bar
        rejects("panel x=700 y=60 w=200 h=10\n", "leaves the 800x480 canvas");
        rejects("panel x=0 y=60 w=10 h=10 colour=red\n", "unknown key");
        rejects("panel x=0 x=1 y=60 w=10 h=10\n", "repeated key");
        rejects("value x=1 y=60 size=20 signal=" + com.github.shariest.g70.vehicle.Telemetry.LABELS.length + "\n", "signal must be 0.." + (com.github.shariest.g70.vehicle.Telemetry.LABELS.length - 1));    // only Telemetry indexes
        rejects("value x=1 y=60 size=NaN signal=0\n", "size must be");
        rejects("value x=1 y=60 size=20 signal=0 dp=3\n", "dp must be 0..2");
        rejects("bar x=0 y=60 w=10 h=10 signal=9 min=5\n", "min and max go together");
        rejects("bar x=0 y=60 w=10 h=10 signal=9 min=5 max=5\n", "min must be below max");
        rejects("bar x=0 y=60 w=10 h=10 signal=9 dir=left\n", "dir is right or up");
        rejects("text x=1 y=60 size=20 color=auto text=A\n", "auto colour needs a signal");
        rejects("text x=1 y=60 size=20 color=#12345 text=A\n", "unknown colour");
        rejects("text x=1 y=60 size=20 text=\n", "text is 1..40");
        rejects("text x=1 y=60 size=20 text=tab\there\n", "control character");
        StringBuilder many = new StringBuilder(), big = new StringBuilder("g70-dashboard 1\n");
        for (int i = 0; i <= CustomLayout.MAX_ITEMS; i++) many.append("panel x=0 y=60 w=10 h=10\n");
        rejects(many.toString(), "more than 80 items");
        while (big.length() <= CustomLayout.MAX_BYTES) big.append("# padding padding padding padding\n");
        try { CustomLayout.parse(big + "panel x=0 y=60 w=10 h=10\n"); throw new AssertionError("oversized accepted"); }
        catch (IllegalArgumentException expected) { check(expected.getMessage().contains("larger than"), "size limit"); }
        System.out.println("PASS " + checks + " custom layout checks");
    }
}
