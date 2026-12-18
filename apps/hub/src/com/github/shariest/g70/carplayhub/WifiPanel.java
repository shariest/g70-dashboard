package com.github.shariest.g70.carplayhub;

import com.github.shariest.g70.i18n.UiText;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.net.wifi.ScanResult;
import android.net.wifi.SupplicantState;
import android.net.wifi.WifiConfiguration;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.SystemClock;
import android.text.InputType;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/**
 * Wi-Fi hotspot chooser on the installed Android Wi-Fi stack (Genesis G70 fork). Opening it changes nothing: Wi-Fi is
 * switched and a network joined only by a tap. Not run on a car: this head unit may have no Wi-Fi device, and then the
 * first step fails and says so (WifiJoin).
 */
public final class WifiPanel implements Runnable {
    private final Activity activity;
    private final WifiManager wifi;
    private final Handler ui = new Handler();
    private LinearLayout root, list;
    private TextView status, message;
    private String shown;   // the rows as drawn: rebuilt only when they change, or a press could land on a new row
    private AlertDialog dialog;
    private final WifiJoin join = new WifiJoin(new WifiJoin.Radio() {
        public int state() { return wifi == null ? -1 : wifi.getWifiState(); }
        public boolean power(boolean on) { return wifi != null && wifi.setWifiEnabled(on); }
        public boolean scan() { return wifi.startScan(); }
        public List<WifiJoin.Net> found() { return scanned(); }
        public int join(String ssid, String key) {
            List<WifiConfiguration> saved = wifi.getConfiguredNetworks();
            if (saved != null) for (WifiConfiguration old : saved) if (old.SSID != null && ssid.equals(WifiJoin.ssid(plain(old.SSID)))) wifi.removeNetwork(old.networkId);
            WifiConfiguration c = new WifiConfiguration();
            c.SSID = ssid;
            if (key == null) c.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE); else c.preSharedKey = key;
            int id = wifi.addNetwork(c);
            // shortcut: choosing one network leaves the other saved ones disabled, re-enable them after a join when
            // more than one hotspot is used
            if (id < 0 || !wifi.enableNetwork(id, true)) return -1;
            wifi.reconnect(); wifi.saveConfiguration();
            return id;
        }
        public int joined() {
            WifiInfo info = wifi.getConnectionInfo();
            return info != null && info.getSupplicantState() == SupplicantState.COMPLETED && info.getIpAddress() != 0 ? info.getNetworkId() : -1;
        }
    });

    public WifiPanel(Activity activity, WifiManager wifi) { this.activity = activity; this.wifi = wifi; }

    public void show(LinearLayout parent) {
        stop();
        root = parent; shown = null;
        root.addView(Look.note(activity, UiText.t("휴대폰의 Wi-Fi 핫스팟(테더링)에 연결합니다. 이 내비에 Wi-Fi 장치가 있는지는 확인되지 않았습니다. 없으면 켜기에서 실패합니다. 정차 상태에서 사용하세요.")));
        status = Look.panel(activity, HubIcon.Kind.RADIO, "");
        root.addView(status);
        message = Look.note(activity, "");
        message.setTextColor(Look.TXT);
        root.addView(message);
        LinearLayout actions = new LinearLayout(activity);
        button(actions, UiText.t("Wi-Fi 켜고 찾기"), new Runnable() { public void run() { join.search(SystemClock.elapsedRealtime()); refresh(); } });
        button(actions, UiText.t("Wi-Fi 끄기"), new Runnable() { public void run() { join.off(); refresh(); } });
        root.addView(actions);
        root.addView(Look.heading(activity, UiText.t("찾은 네트워크")));
        list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        root.addView(list);
        root.addView(Look.note(activity, UiText.t("연결되면 내비가 휴대폰 데이터를 쓸 수 있습니다. 계기판의 앱 업데이트는 블루투스 테더링으로만 받습니다.")));
        run();
    }
    public void stop() {
        ui.removeCallbacks(this);
        if (dialog != null) { dialog.dismiss(); dialog = null; }
        root = null;
    }
    public void run() {
        if (root == null) return;
        join.tick(SystemClock.elapsedRealtime());
        refresh();
        ui.postDelayed(this, 750);
    }

    private void button(LinearLayout row, String title, Runnable click) {
        TextView b = Look.button(activity, title);
        if (row.getChildCount() == 0) b.setBackgroundDrawable(Look.look(Look.ACC, Look.ICE, 11));
        row.addView(b, Look.cell(54, row.getChildCount() == 0 ? 0 : 10, 8));
        Look.tap(b, click);
    }
    private static String plain(String ssid) {
        return ssid != null && ssid.length() > 1 && ssid.startsWith("\"") && ssid.endsWith("\"") ? ssid.substring(1, ssid.length() - 1) : ssid;
    }
    private void refresh() {
        if (root == null) return;
        List<WifiJoin.Net> nets = new ArrayList<WifiJoin.Net>();
        String state;
        try {
            int s = wifi == null ? -1 : wifi.getWifiState();
            WifiInfo info = s == 3 ? wifi.getConnectionInfo() : null;
            int ip = info == null ? 0 : info.getIpAddress();
            if (s == 3 && info != null && info.getSupplicantState() == SupplicantState.COMPLETED && ip != 0)
                state = UiText.t("연결됨") + " · " + plain(info.getSSID()) + " · " + (ip & 255) + "." + (ip >> 8 & 255) + "." + (ip >> 16 & 255) + "." + (ip >> 24 & 255);
            else state = s == 3 ? UiText.t("Wi-Fi 켜짐 · 연결 안 됨") : s == 2 ? UiText.t("Wi-Fi 켜는 중") : s == 1 ? UiText.t("Wi-Fi 꺼짐") : UiText.t("Wi-Fi 상태 확인 불가");
            if (s == 3) nets = WifiJoin.tidy(scanned());
        } catch (RuntimeException e) { state = UiText.t("Wi-Fi 상태 확인 불가") + " (" + e.getClass().getSimpleName() + ")"; }
        status.setText(state);
        String note = join.note().length() == 0 ? "" : UiText.t(join.note());
        if (join.name().length() > 0) note = join.name() + " · " + note;
        if (join.detail().length() > 0) note += " (" + join.detail() + ")";
        message.setText(note);
        message.setVisibility(note.length() == 0 ? android.view.View.GONE : android.view.View.VISIBLE);
        StringBuilder rows = new StringBuilder();
        for (WifiJoin.Net n : nets) rows.append(n.name).append('\n').append(n.security).append('\n').append(bars(n.level)).append('\n');
        if (rows.toString().equals(shown)) return;
        shown = rows.toString();
        list.removeAllViews();
        if (nets.isEmpty()) list.addView(Look.note(activity, UiText.t("휴대폰 핫스팟을 켜고 ‘Wi-Fi 켜고 찾기’를 누르세요.")));
        for (final WifiJoin.Net n : nets) {
            int kind = WifiJoin.security(n.security);
            TextView b = Look.button(activity, n.name + "    ·    " + UiText.t("신호") + " " + bars(n.level) + "/4    ·    "
                + (kind == WifiJoin.OPEN ? UiText.t("비밀번호 없음") : kind == WifiJoin.PASSWORD ? UiText.t("비밀번호") : UiText.t("지원 안 함")));
            b.setGravity(Gravity.CENTER_VERTICAL); b.setPadding(16, 0, 10, 0);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, 54); p.topMargin = 6;
            list.addView(b, p);
            Look.tap(b, new Runnable() { public void run() { choose(n); } });
        }
    }
    private List<WifiJoin.Net> scanned() {
        List<WifiJoin.Net> nets = new ArrayList<WifiJoin.Net>();
        List<ScanResult> all = wifi.getScanResults();
        if (all != null) for (ScanResult r : all) nets.add(new WifiJoin.Net(r.SSID, r.capabilities, r.level));
        return nets;
    }
    private static int bars(int level) { return WifiManager.calculateSignalLevel(level, 5); }
    private void choose(final WifiJoin.Net net) {
        if (WifiJoin.security(net.security) != WifiJoin.PASSWORD) { join.join(net, "", SystemClock.elapsedRealtime()); refresh(); return; }
        final EditText key = new EditText(activity);
        key.setSingleLine(true);
        // shown as typed: a hidden password cannot be checked on a car screen
        key.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        key.setHint(UiText.t("Wi-Fi 비밀번호"));
        dialog = Look.dialog(activity).setTitle(net.name).setView(key)
            .setPositiveButton(UiText.t("연결"), new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int which) {
                join.join(net, key.getText().toString(), SystemClock.elapsedRealtime()); refresh();
            }})
            .setNegativeButton(UiText.t("취소"), null).show();
    }
}
