package com.github.shariest.g70.capture;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** One screen: pick the paired car once, start/stop a capture, drop markers, share the files. */
public final class CaptureActivity extends Activity {
    private static final int PERMISSIONS = 1;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresh = new Runnable() { public void run() { render(); handler.postDelayed(this, 500); } };
    private TextView status;
    private Button device, toggle, mark, share;
    private Runnable afterPermission;
    private String notice;

    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);
        TextView title = new TextView(this);
        title.setText("G70 캡처");
        title.setTextSize(26);
        status = new TextView(this);
        status.setTextSize(17);
        status.setPadding(0, pad / 2, 0, pad);
        root.addView(title);
        root.addView(status);
        device = button(root, "차량 선택", v -> chooseDevice());
        toggle = button(root, "캡처 시작", v -> toggle());
        mark = button(root, "지금 표시 (마커)", v -> startService(new Intent(this, CaptureService.class).setAction(CaptureService.ACTION_MARK)));
        share = button(root, "마지막 캡처 공유", v -> share());
        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        scroll.addView(root);
        setContentView(scroll);
    }

    protected void onResume() { super.onResume(); handler.post(refresh); }
    protected void onPause() { handler.removeCallbacks(refresh); super.onPause(); }

    private Button button(LinearLayout root, String text, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(18);
        b.setOnClickListener(click);
        root.addView(b, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return b;
    }

    private SharedPreferences prefs() { return getSharedPreferences("capture", MODE_PRIVATE); }

    private void render() {
        CaptureService.Status s = CaptureService.STATUS;
        StringBuilder text = new StringBuilder();
        String car = prefs().getString("name", null);
        text.append("차량: ").append(car == null ? "선택 안 됨" : car).append('\n');
        text.append("상태: ").append(s.state).append('\n');
        if (s.receiving) {
            long seconds = (System.currentTimeMillis() - s.startedAt) / 1000;
            text.append(String.format(Locale.US, "경과: %d:%02d\n", seconds / 60, seconds % 60));
            text.append(String.format(Locale.US, "받은 데이터: %.1f KB (프레임 약 %d개)\n", s.bytes / 1024.0, s.bytes / 264));
            text.append("마커: ").append(s.marks).append('\n');
        }
        if (s.name != null) text.append("파일: 다운로드/G70Capture/").append(s.name).append(".bin\n");
        if (notice != null) text.append('\n').append(notice);
        status.setText(text);
        toggle.setText(s.running ? "캡처 중지" : "캡처 시작");
        device.setEnabled(!s.running);
        mark.setEnabled(s.receiving);
        share.setEnabled(!s.running && s.data != null);
    }

    private void toggle() {
        if (CaptureService.STATUS.running) {
            startService(new Intent(this, CaptureService.class).setAction(CaptureService.ACTION_STOP));
            return;
        }
        if (!permitted(this::toggle)) return;
        String address = prefs().getString("address", null);
        if (address == null) { chooseDevice(); return; }
        notice = null;
        startForegroundService(new Intent(this, CaptureService.class)
            .setAction(CaptureService.ACTION_START).putExtra(CaptureService.EXTRA_ADDRESS, address));
    }

    private void chooseDevice() {
        if (!permitted(this::chooseDevice)) return;
        BluetoothAdapter adapter = getSystemService(BluetoothManager.class).getAdapter();
        if (adapter == null || !adapter.isEnabled()) { notice = "휴대폰 블루투스를 켜 주세요."; render(); return; }
        final List<BluetoothDevice> devices = new ArrayList<>(adapter.getBondedDevices());
        if (devices.isEmpty()) { notice = "페어링된 기기가 없습니다. 먼저 차와 블루투스로 연결해 주세요."; render(); return; }
        String[] names = new String[devices.size()];
        for (int i = 0; i < names.length; i++) {
            String name = devices.get(i).getName();
            names[i] = name == null ? devices.get(i).getAddress() : name;
        }
        new AlertDialog.Builder(this).setTitle("차량 선택 (페어링된 기기)").setItems(names, (dialog, which) -> {
            prefs().edit().putString("address", devices.get(which).getAddress()).putString("name", names[which]).apply();
            notice = null;
            render();
        }).show();
    }

    /** Bluetooth access is required; the notification permission is only asked for alongside it. */
    private boolean permitted(Runnable retry) {
        if (Build.VERSION.SDK_INT < 31 || checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED) return true;
        List<String> ask = new ArrayList<>();
        ask.add(Manifest.permission.BLUETOOTH_CONNECT);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            ask.add(Manifest.permission.POST_NOTIFICATIONS);
        afterPermission = retry;
        requestPermissions(ask.toArray(new String[0]), PERMISSIONS);
        return false;
    }

    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        Runnable retry = afterPermission;
        afterPermission = null;
        if (code != PERMISSIONS) return;
        if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED) {
            if (retry != null) retry.run();
        } else {
            notice = "'근처 기기' 권한이 있어야 차와 연결할 수 있습니다.";
            render();
        }
    }

    private void share() {
        Uri data = CaptureService.STATUS.data, index = CaptureService.STATUS.index;
        if (data == null) return;
        ArrayList<Uri> files = new ArrayList<>();
        files.add(data);
        if (index != null) files.add(index);
        Intent send = new Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*")
            .putParcelableArrayListExtra(Intent.EXTRA_STREAM, files).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(send, "캡처 파일 공유"));
    }
}
