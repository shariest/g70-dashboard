package com.github.shariest.g70.capture;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothSocket;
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
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** One screen: pick the paired car once, start/stop a capture, drop markers, share the files,
 * send a dashboard layout file to the car's CUSTOM tab, and bring the dashboard up on the car's screen. */
public final class CaptureActivity extends Activity {
    private static final int PERMISSIONS = 1, PICK_LAYOUT = 2, MAX_LAYOUT_BYTES = 8192;
    /** Must match BtExportService.LAYOUT in the car's dashboard app. */
    private static final UUID LAYOUT = UUID.fromString("41ca2032-dd23-4766-b86e-0ce85482037c");
    /** Must match BtExportService.OPEN in the car's dashboard app. */
    private static final UUID OPEN = UUID.fromString("9d0a4c0e-6f0b-4c57-8f2e-5b1d3f7a2c64");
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
        button(root, "차량 계기판 열기", v -> openDashboard());
        device = button(root, "차량 선택", v -> chooseDevice());
        toggle = button(root, "캡처 시작", v -> toggle());
        mark = button(root, "지금 표시 (마커)", v -> startService(new Intent(this, CaptureService.class).setAction(CaptureService.ACTION_MARK)));
        share = button(root, "마지막 캡처 공유", v -> share());
        button(root, "대시보드 보내기 (CUSTOM 탭)", v -> pickLayout());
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

    private void openDashboard() {
        if (!permitted(this::openDashboard)) return;
        final String address = prefs().getString("address", null);
        if (address == null) { chooseDevice(); return; }
        notice = "계기판을 여는 중…";
        render();
        new Thread(() -> {
            String outcome;
            BluetoothSocket socket = null;
            try {
                BluetoothAdapter adapter = getSystemService(BluetoothManager.class).getAdapter();
                if (adapter == null || !adapter.isEnabled()) throw new IOException("휴대폰 블루투스가 꺼져 있습니다");
                socket = adapter.getRemoteDevice(address).createRfcommSocketToServiceRecord(OPEN);
                socket.connect();
                InputStream in = socket.getInputStream();
                outcome = in.read() == 'O' && in.read() == 'K' ? "차량 화면에 계기판을 열었습니다." : "차의 응답을 받지 못했습니다. 차량 화면을 확인해 주세요.";
            } catch (IOException | RuntimeException failed) {
                outcome = "열지 못했습니다: " + (failed.getMessage() == null ? failed.getClass().getSimpleName() : failed.getMessage())
                    + "\n차 시동과 블루투스 연결, 차의 계기판 앱이 0.0.8 이상인지 확인해 주세요.";
            } finally {
                if (socket != null) try { socket.close(); } catch (IOException ignored) { }
            }
            final String shown = outcome;
            runOnUiThread(() -> { notice = shown; render(); });
        }, "g70-open").start();
    }

    private void pickLayout() {
        if (!permitted(this::pickLayout)) return;
        if (prefs().getString("address", null) == null) { chooseDevice(); return; }
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), PICK_LAYOUT);
    }

    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICK_LAYOUT || result != RESULT_OK || data == null || data.getData() == null) return;
        final Uri file = data.getData();
        final String address = prefs().getString("address", null);
        notice = "대시보드를 보내는 중…";
        render();
        new Thread(() -> {
            final String outcome = sendLayout(file, address);
            runOnUiThread(() -> { notice = outcome; render(); });
        }, "g70-layout-send").start();
    }

    /** Uploads one layout file; the car validates it and answers OK or ERR with the reason. */
    private String sendLayout(Uri file, String address) {
        BluetoothSocket socket = null;
        try {
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            try (InputStream in = getContentResolver().openInputStream(file)) {
                if (in == null) throw new IOException("파일을 열 수 없습니다");
                byte[] buffer = new byte[4096];
                for (int n; (n = in.read(buffer)) >= 0; ) {
                    body.write(buffer, 0, n);
                    if (body.size() > MAX_LAYOUT_BYTES) return "보내지 않았습니다: 파일이 " + MAX_LAYOUT_BYTES + "바이트보다 큽니다. 대시보드 레이아웃 파일이 맞는지 확인하세요.";
                }
            }
            if (body.size() == 0) return "보내지 않았습니다: 빈 파일입니다.";
            BluetoothAdapter adapter = getSystemService(BluetoothManager.class).getAdapter();
            if (adapter == null || !adapter.isEnabled()) return "보내지 않았습니다: 휴대폰 블루투스가 꺼져 있습니다.";
            socket = adapter.getRemoteDevice(address).createRfcommSocketToServiceRecord(LAYOUT);
            socket.connect();
            OutputStream out = socket.getOutputStream();
            out.write(("G70-DASHBOARD " + body.size() + "\n").getBytes("UTF-8"));
            out.write(body.toByteArray());
            out.flush();
            StringBuilder reply = new StringBuilder();
            InputStream in = socket.getInputStream();
            for (int b; reply.length() < 200 && (b = in.read()) >= 0 && b != '\n'; ) reply.append((char) b);
            String answer = reply.toString();
            if (answer.equals("OK")) return "차의 CUSTOM 탭에 저장했습니다.";
            if (answer.startsWith("ERR ")) return "차가 이 레이아웃을 받지 않았습니다: " + answer.substring(4);
            return "차의 응답을 받지 못했습니다. CUSTOM 탭을 확인해 주세요.";
        } catch (IOException | RuntimeException failed) {
            return "전송 실패: " + (failed.getMessage() == null ? failed.getClass().getSimpleName() : failed.getMessage()) + "\n차 시동과 블루투스 연결을 확인해 주세요.";
        } finally {
            if (socket != null) try { socket.close(); } catch (IOException ignored) { }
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
