import com.github.shariest.g70.carplayhub.WifiJoin;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class WifiJoinTest {
    /** A head unit's radio: with a device it turns on and connects, without one it stays off whatever is asked. */
    static class Radio implements WifiJoin.Radio {
        int state = 1, connected = -1, nextId = 7, scans;
        boolean device = true, accepts = true, service = true, rightKey = true;
        List<WifiJoin.Net> seen = new ArrayList<WifiJoin.Net>();
        String ssid, key;
        void need() { if (!service) throw new NullPointerException(); }
        public int state() { need(); return state; }
        public boolean power(boolean on) { need(); if (accepts && device) state = on ? 3 : 1; return accepts; }
        public boolean scan() { scans++; return true; }
        public List<WifiJoin.Net> found() { return seen; }
        public int join(String ssid, String key) { this.ssid = ssid; this.key = key; if (rightKey) connected = nextId; return nextId; }
        public int joined() { return connected; }
    }
    static WifiJoin.Net net(String name, String security, int level) { return new WifiJoin.Net(name, security, level); }

    public static void main(String[] args) {
        // no Wi-Fi device: the request is taken, the state never turns on, and the deadline ends the wait with the reason
        Radio r = new Radio(); r.device = false;
        WifiJoin j = new WifiJoin(r);
        j.search(0);
        assert j.step() == WifiJoin.STARTING && j.note().contains("켜는 중");
        j.tick(11999); assert j.step() == WifiJoin.STARTING;
        j.tick(12000);
        assert j.step() == WifiJoin.IDLE && j.note().contains("켜지지 않았습니다") && j.detail().equals("state 1") && r.scans == 0;

        // the request is refused outright
        r = new Radio(); r.accepts = false; r.state = 4; j = new WifiJoin(r); j.search(0);
        assert j.step() == WifiJoin.IDLE && j.note().contains("거부") && j.detail().equals("state 4");

        // no Wi-Fi service at all: the exception is reported, not thrown at the screen
        r = new Radio(); r.service = false; j = new WifiJoin(r); j.search(0);
        assert j.step() == WifiJoin.IDLE && j.note().contains("사용할 수 없습니다") && j.detail().equals("NullPointerException");
        j.off(); assert j.note().contains("사용할 수 없습니다");

        // with a device: on, scan, list, join with a password
        r = new Radio(); j = new WifiJoin(r);
        j.search(100); assert j.step() == WifiJoin.STARTING;
        j.tick(900); assert j.step() == WifiJoin.SEARCHING && r.scans == 1;
        j.tick(5000); assert j.step() == WifiJoin.SEARCHING;          // nothing seen yet
        r.seen.add(net("My Phone", "[WPA2-PSK-CCMP][ESS]", -50));
        j.tick(6000); assert j.step() == WifiJoin.IDLE && j.note().isEmpty();
        r.rightKey = false;
        j.join(r.seen.get(0), "short", 7000);                           // never sent to the radio
        assert j.step() == WifiJoin.IDLE && j.note().contains("8~63") && r.ssid == null;
        j.join(r.seen.get(0), "wrong-password", 7000);
        assert j.step() == WifiJoin.JOINING && j.name().equals("My Phone") && r.ssid.equals("\"My Phone\"") && r.key.equals("\"wrong-password\"");
        r.connected = 3;                                                // still on another saved network: not a success
        j.tick(36999); assert j.step() == WifiJoin.JOINING;
        j.tick(37000); assert j.step() == WifiJoin.IDLE && j.note().contains("연결하지 못했습니다") && j.name().isEmpty();
        r.rightKey = true;
        j.join(r.seen.get(0), "right-password", 40000);
        j.tick(41000); assert j.step() == WifiJoin.IDLE && j.note().isEmpty();

        // already on: search goes straight to the scan; an empty air ends with what to do, not a hang
        r = new Radio(); r.state = 3; j = new WifiJoin(r); j.search(0);
        assert j.step() == WifiJoin.SEARCHING && r.scans == 1;
        j.tick(12000); assert j.step() == WifiJoin.IDLE && j.note().contains("핫스팟");

        // an open network needs no password; an enterprise one is refused before the radio is asked
        j.join(net("Cafe", "[ESS]", -60), "", 0);
        assert j.step() == WifiJoin.JOINING && r.key == null && r.ssid.equals("\"Cafe\"");
        r.ssid = null; j.join(net("Office", "[WPA2-EAP-CCMP][ESS]", -60), "x", 0);
        assert j.step() == WifiJoin.IDLE && j.note().contains("연결할 수 없습니다") && r.ssid == null;
        j.off(); assert r.state == 1 && j.note().isEmpty();

        // names: plain ASCII is quoted; a Korean phone name, an emoji or a quote goes as the hex of its UTF-8 bytes
        assert WifiJoin.ssid("AndroidAP_1234").equals("\"AndroidAP_1234\"");
        assert WifiJoin.ssid("가").equals("eab080");
        assert WifiJoin.ssid("라이언의 iPhone").equals("eb9dbcec9db4ec96b8ec9d98206950686f6e65");
        assert WifiJoin.ssid("🚗").equals("f09f9a97");
        assert WifiJoin.ssid("a\"b").equals("612262");
        // keys: a passphrase is quoted, 64 hex digits are a raw key
        String raw = "0123456789abcdef0123456789ABCDEF0123456789abcdef0123456789abcdef";
        assert WifiJoin.key("12345678").equals("\"12345678\"") && WifiJoin.key(raw).equals(raw);
        assert WifiJoin.keyProblem("12345678") == null && WifiJoin.keyProblem(raw) == null;
        assert WifiJoin.keyProblem("") != null && WifiJoin.keyProblem(null) != null && WifiJoin.keyProblem("1234567") != null;
        assert WifiJoin.keyProblem(raw + "0") != null && WifiJoin.keyProblem("비밀번호12345") != null;
        assert WifiJoin.security("[WPA-PSK-TKIP][WPA2-PSK-CCMP][ESS]") == WifiJoin.PASSWORD && WifiJoin.security("[ESS]") == WifiJoin.OPEN;
        assert WifiJoin.security("[WEP][ESS]") == WifiJoin.UNSUPPORTED && WifiJoin.security("[WPA2-EAP-CCMP]") == WifiJoin.UNSUPPORTED;

        // the list: one row per name with its strongest signal, strongest first, hidden names left out, at most 12
        List<WifiJoin.Net> list = WifiJoin.tidy(Arrays.asList(net("B", "", -70), net("A", "", -80), net("", "", -10), net(null, "", -10),
            net("A", "[WPA2-PSK]", -40), null));
        assert list.size() == 2 && list.get(0).name.equals("A") && list.get(0).level == -40 && list.get(1).name.equals("B");
        List<WifiJoin.Net> many = new ArrayList<WifiJoin.Net>();
        for (int i = 0; i < 30; i++) many.add(net("n" + i, "", -i));
        assert WifiJoin.tidy(many).size() == 12 && WifiJoin.tidy(many).get(11).name.equals("n11") && WifiJoin.tidy(null).isEmpty();
        System.out.println("PASS: Wi-Fi join steps, failures, names and keys");
    }
}
