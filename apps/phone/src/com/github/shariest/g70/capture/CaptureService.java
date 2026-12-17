package com.github.shariest.g70.capture;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothSocket;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.Uri;
import android.os.Environment;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.MediaStore;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.UUID;

/** Foreground capture so a drive keeps recording with the screen off. Receive only: nothing is sent to the car. */
public final class CaptureService extends Service {
    static final String ACTION_START = "start", ACTION_STOP = "stop", ACTION_MARK = "mark", EXTRA_ADDRESS = "address";
    /** Must match BtExportService.SERVICE in the car's dashboard app. */
    static final UUID SERVICE = UUID.fromString("f696ba82-3da4-474b-ba58-ecaef925279b");
    private static final String CHANNEL = "capture";

    static final class Status {
        volatile boolean running, receiving;
        volatile String state = "대기", name;
        volatile long startedAt, bytes;
        volatile int marks;
        volatile Uri data, index;
    }
    static final Status STATUS = new Status();

    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile BluetoothSocket socket;
    private volatile CaptureLog log;
    private volatile boolean stopping;
    private volatile Thread worker;
    private PowerManager.WakeLock wake;

    public IBinder onBind(Intent intent) { return null; }

    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_START.equals(action) && worker == null) {
            startForeground(1, notification("연결 중…"), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
            wake = ((PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "g70:capture");
            wake.acquire(6 * 60 * 60 * 1000L);
            final String address = intent.getStringExtra(EXTRA_ADDRESS);
            stopping = false;
            STATUS.running = true; STATUS.receiving = false; STATUS.state = "연결 중";
            STATUS.bytes = 0; STATUS.marks = 0;
            worker = new Thread(() -> capture(address), "g70-capture");
            worker.start();
        } else if (ACTION_STOP.equals(action)) {
            stopping = true;
            close(socket);
            if (worker == null) stopSelf();
        } else if (ACTION_MARK.equals(action)) {
            CaptureLog current = log;
            if (current != null) try { current.mark(System.currentTimeMillis()); STATUS.marks++; } catch (IOException ignored) { }
            if (worker == null) stopSelf();
        } else if (worker == null) stopSelf();
        return START_NOT_STICKY;
    }

    private void capture(String address) {
        BluetoothSocket s = null;
        boolean started = false;
        String error = null;
        try {
            BluetoothAdapter adapter = ((BluetoothManager) getSystemService(BLUETOOTH_SERVICE)).getAdapter();
            if (adapter == null || !adapter.isEnabled()) throw new IOException("블루투스가 꺼져 있습니다");
            s = adapter.getRemoteDevice(address).createRfcommSocketToServiceRecord(SERVICE);
            socket = s;
            if (stopping) return;
            s.connect();
            String name = "g70-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date());
            Uri dataUri = create(name + ".bin", "application/octet-stream");
            Uri indexUri = create(name + "-index.txt", "text/plain");
            OutputStream data = getContentResolver().openOutputStream(dataUri);
            OutputStream indexStream = getContentResolver().openOutputStream(indexUri);
            if (data == null || indexStream == null) { close(data); close(indexStream); throw new IOException("저장 파일을 열 수 없습니다"); }
            Writer index = new OutputStreamWriter(indexStream, "UTF-8");
            long now = System.currentTimeMillis();
            log = new CaptureLog(data, index, now);
            started = true;
            STATUS.name = name; STATUS.data = dataUri; STATUS.index = indexUri;
            STATUS.startedAt = now; STATUS.receiving = true; STATUS.state = "수신 중";
            notifyText("수신 중 · " + name);
            InputStream in = s.getInputStream();
            byte[] buffer = new byte[8192];
            while (!stopping) {
                int n = in.read(buffer);
                if (n < 0) break;
                if (n > 0) { log.write(buffer, n, System.currentTimeMillis()); STATUS.bytes = log.bytes(); }
            }
        } catch (IOException | RuntimeException failed) {
            if (!stopping) error = failed.getMessage() == null ? failed.getClass().getSimpleName() : failed.getMessage();
        } finally {
            CaptureLog current = log;
            log = null;
            if (current != null) try { current.close(System.currentTimeMillis()); } catch (IOException ignored) { }
            close(s);
            STATUS.receiving = false;
            STATUS.state = started ? (error == null ? "저장됨" : "저장됨 (연결 끊김)") : (error == null ? "대기" : "연결 실패: " + error);
            STATUS.running = false;
            main.post(() -> {
                worker = null;
                if (wake != null && wake.isHeld()) wake.release();
                stopForeground(STOP_FOREGROUND_REMOVE);
                stopSelf();
            });
        }
    }

    private Uri create(String name, String mime) throws IOException {
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
        values.put(MediaStore.MediaColumns.MIME_TYPE, mime);
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/G70Capture");
        Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
        if (uri == null) throw new IOException("저장 파일을 만들 수 없습니다");
        return uri;
    }

    private Notification notification(String text) {
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL, "캡처", NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, CaptureActivity.class), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL).setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("G70 캡처").setContentText(text).setContentIntent(open).setOngoing(true).build();
    }

    private void notifyText(String text) { getSystemService(NotificationManager.class).notify(1, notification(text)); }

    private static void close(Closeable c) {
        if (c != null) try { c.close(); } catch (IOException ignored) { }
    }
}
