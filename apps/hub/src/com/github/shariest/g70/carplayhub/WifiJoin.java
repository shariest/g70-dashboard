package com.github.shariest.g70.carplayhub;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Joins a phone's Wi-Fi hotspot one step per tick, so nothing waits on the UI thread. Whether this head unit has a
 * Wi-Fi device at all is not known: every step has a deadline and ends in a stated failure instead of hanging.
 */
public final class WifiJoin {
    public interface Radio {
        /** WifiManager.getWifiState(): 1 off, 2 turning on, 3 on. Anything else is not a working radio. */
        int state() throws Exception;
        boolean power(boolean on) throws Exception;
        boolean scan() throws Exception;
        /** The networks of the last scan as the radio reported them, or null. */
        List<Net> found() throws Exception;
        /** Saves the network in place of a saved one of the same name and asks to join it: its id, or -1. */
        int join(String ssid, String key) throws Exception;
        /** The id of the network that is connected and has an address, or -1. */
        int joined() throws Exception;
    }
    public static final class Net {
        public final String name, security;
        public final int level;
        public Net(String name, String security, int level) { this.name = name; this.security = security == null ? "" : security; this.level = level; }
    }
    public static final int OPEN = 0, PASSWORD = 1, UNSUPPORTED = 2;
    public static final int IDLE = 0, STARTING = 1, SEARCHING = 2, JOINING = 3;
    static final long START_MS = 12000, SEARCH_MS = 12000, JOIN_MS = 30000;
    static final int LISTED = 12;

    private final Radio radio;
    private int step, target = -1;
    private long until;
    private String note = "", detail = "", name = "";
    public WifiJoin(Radio radio) { this.radio = radio; }
    public int step() { return step; }
    /** Progress or the last failure, in Korean (a UiText key); "" when there is nothing to say. */
    public String note() { return note; }
    /** What the radio answered when a step failed, for a bug report; "" otherwise. */
    public String detail() { return detail; }
    /** The network a join is about; "" otherwise. */
    public String name() { return name; }

    private void say(int next, String text, String why) { step = next; note = text; detail = why; if (next != JOINING) name = ""; }
    private void broken(Exception e) { say(IDLE, "Wi-Fi 기능을 사용할 수 없습니다.", e.getClass().getSimpleName()); }

    /** Turns Wi-Fi on when it is off, then looks for networks. */
    public void search(long now) {
        try {
            int state = radio.state();
            if (state == 3) scan(now);
            else if (!radio.power(true)) say(IDLE, "Wi-Fi 켜기 요청이 거부되었습니다. 이 내비에 Wi-Fi 장치가 없을 수 있습니다.", "state " + state);
            else { say(STARTING, "Wi-Fi 켜는 중", ""); until = now + START_MS; }
        } catch (Exception e) { broken(e); }
    }
    private void scan(long now) throws Exception {
        if (!radio.scan()) { say(IDLE, "Wi-Fi 검색을 시작하지 못했습니다.", ""); return; }
        say(SEARCHING, "주변 Wi-Fi 찾는 중", ""); until = now + SEARCH_MS;
    }
    public void off() {
        try { say(IDLE, radio.power(false) ? "" : "Wi-Fi 끄기 요청이 거부되었습니다.", ""); } catch (Exception e) { broken(e); }
    }
    /** key is the password as typed; it is ignored for an open network. */
    public void join(Net net, String key, long now) {
        int kind = security(net.security);
        String problem = kind == UNSUPPORTED ? "이 보안 방식의 네트워크에는 연결할 수 없습니다." : kind == PASSWORD ? keyProblem(key) : null;
        if (problem != null) { say(IDLE, problem, ""); return; }
        try {
            int id = radio.join(ssid(net.name), kind == PASSWORD ? key(key) : null);
            if (id < 0) { say(IDLE, "네트워크를 저장하지 못했습니다.", ""); return; }
            target = id; name = net.name; until = now + JOIN_MS;
            say(JOINING, "연결 중", "");
        } catch (Exception e) { broken(e); }
    }
    /** Call about once a second while the screen is shown. */
    public void tick(long now) {
        try {
            if (step == STARTING) {
                int state = radio.state();
                if (state == 3) scan(now);
                else if (now >= until) say(IDLE, "Wi-Fi가 켜지지 않았습니다. 이 내비에 Wi-Fi 장치가 없을 수 있습니다.", "state " + state);
            } else if (step == SEARCHING) {
                if (!tidy(radio.found()).isEmpty()) say(IDLE, "", "");
                else if (now >= until) say(IDLE, "주변에서 Wi-Fi를 찾지 못했습니다. 휴대폰 핫스팟을 켜고 다시 찾으세요.", "");
            } else if (step == JOINING) {
                if (radio.joined() == target) say(IDLE, "", "");
                else if (now >= until) say(IDLE, "연결하지 못했습니다. 비밀번호와 휴대폰 핫스팟을 확인하세요.", "");
            }
        } catch (Exception e) { broken(e); }
    }

    /** WifiConfiguration.SSID: plain ASCII in quotes, anything else as the hex of its UTF-8 bytes (Korean phone names, emoji). */
    public static String ssid(String name) {
        if (name.matches("[ -~]+") && name.indexOf('"') < 0 && name.indexOf('\\') < 0) return '"' + name + '"';
        byte[] bytes;
        try { bytes = name.getBytes("UTF-8"); } catch (java.io.UnsupportedEncodingException e) { throw new IllegalStateException(e); }
        StringBuilder hex = new StringBuilder();
        for (byte b : bytes) hex.append(Character.forDigit(b >> 4 & 15, 16)).append(Character.forDigit(b & 15, 16));
        return hex.toString();
    }
    /** WifiConfiguration.preSharedKey: a passphrase in quotes, or the 64 hex digits of a raw key as they are. */
    public static String key(String typed) { return typed.matches("[0-9A-Fa-f]{64}") ? typed : '"' + typed + '"'; }
    /** Why a WPA password cannot be right, or null. */
    public static String keyProblem(String typed) {
        if (typed == null || typed.length() == 0) return "비밀번호를 입력하세요.";
        if (typed.matches("[0-9A-Fa-f]{64}")) return null;
        return typed.length() < 8 || typed.length() > 63 || !typed.matches("[ -~]+") ? "Wi-Fi 비밀번호는 영문·숫자·기호 8~63자입니다." : null;
    }
    /** From ScanResult.capabilities such as "[WPA2-PSK-CCMP][ESS]". */
    public static int security(String capabilities) {
        if (capabilities.contains("PSK")) return PASSWORD;
        return capabilities.contains("WEP") || capabilities.contains("EAP") ? UNSUPPORTED : OPEN;
    }
    /** One row per name (its strongest signal), strongest first, at most LISTED rows; hidden networks are left out. */
    public static List<Net> tidy(List<Net> seen) {
        Map<String, Net> best = new LinkedHashMap<String, Net>();
        if (seen != null) for (Net n : seen) {
            if (n == null || n.name == null || n.name.length() == 0) continue;
            Net old = best.get(n.name);
            if (old == null || n.level > old.level) best.put(n.name, n);
        }
        List<Net> out = new ArrayList<Net>(best.values());
        Collections.sort(out, new Comparator<Net>() { public int compare(Net a, Net b) { return b.level - a.level; } });
        return out.size() > LISTED ? new ArrayList<Net>(out.subList(0, LISTED)) : out;
    }
}
