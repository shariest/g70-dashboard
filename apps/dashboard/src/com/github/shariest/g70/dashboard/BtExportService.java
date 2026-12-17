package com.github.shariest.g70.dashboard;

import android.app.Service;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothServerSocket;
import android.bluetooth.BluetoothSocket;
import android.content.Intent;
import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import android.os.IBinder;
import android.util.Log;
import com.github.shariest.g70.vehicle.CustomLayout;
import com.github.shariest.g70.vehicle.CustomStore;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.net.SocketTimeoutException;
import java.util.UUID;

/** Bluetooth capture export for a phone app, independent of the dashboard being on screen.
 * Protocol: a bonded phone opens a secure RFCOMM socket to {@link #SERVICE}; from then on the car
 * streams the raw hscan_mux bytes (the same byte stream the Probe writes to g70_hscan.bin) until
 * the phone closes the socket. Output only: bytes from the phone are read and discarded, so
 * nothing the phone sends can reach the vehicle. One client at a time.
 * A second socket, {@link #LAYOUT}, accepts one thing only: a CUSTOM dashboard layout ({@link LayoutUpload}),
 * which is validated and stored as display settings. It is never executed and never forwarded to the vehicle. */
public final class BtExportService extends Service {
    static final UUID SERVICE = UUID.fromString("f696ba82-3da4-474b-ba58-ecaef925279b");
    static final UUID LAYOUT = UUID.fromString("41ca2032-dd23-4766-b86e-0ce85482037c");
    private static final String TAG = "G70BtExport";
    private volatile boolean running;
    private volatile BluetoothServerSocket listening, layoutListening;
    private volatile ExportPipe current;
    private Thread server, layoutServer;

    public IBinder onBind(Intent intent) { return null; }

    public int onStartCommand(Intent intent, int flags, int startId) {
        if (server == null) {
            running = true;
            server = new Thread(new Runnable() { public void run() { serve(); } }, "g70-bt-export");
            server.setDaemon(true);
            server.start();
            layoutServer = new Thread(new Runnable() { public void run() { receiveLayouts(); } }, "g70-bt-layout");
            layoutServer.setDaemon(true);
            layoutServer.start();
        }
        return START_STICKY;
    }

    public void onDestroy() {
        running = false;
        close(listening);
        close(layoutListening);
        ExportPipe pipe = current;
        if (pipe != null) pipe.close();
        if (server != null) server.interrupt();
        if (layoutServer != null) layoutServer.interrupt();
        super.onDestroy();
    }

    private void serve() {
        while (running) {
            BluetoothServerSocket socket = null;
            try {
                BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
                if (adapter == null || !adapter.isEnabled()) throw new IOException("bluetooth off");
                socket = adapter.listenUsingRfcommWithServiceRecord("G70 HSCAN export", SERVICE);
                listening = socket;
                Log.i(TAG, "listening " + SERVICE);
                while (running) {
                    BluetoothSocket client = socket.accept();
                    Log.i(TAG, "client connected");
                    export(client);
                }
            } catch (IOException failed) {
                if (running) Log.w(TAG, "server: " + failed.getMessage());
            } finally {
                close(socket);
                listening = null;
            }
            if (!pause(5000)) return;
        }
    }

    private void receiveLayouts() {
        while (running) {
            BluetoothServerSocket socket = null;
            try {
                BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
                if (adapter == null || !adapter.isEnabled()) throw new IOException("bluetooth off");
                socket = adapter.listenUsingRfcommWithServiceRecord("G70 dashboard upload", LAYOUT);
                layoutListening = socket;
                Log.i(TAG, "listening for layouts " + LAYOUT);
                while (running) receiveLayout(socket.accept());
            } catch (IOException failed) {
                if (running) Log.w(TAG, "layout server: " + failed.getMessage());
            } finally {
                close(socket);
                layoutListening = null;
            }
            if (!pause(5000)) return;
        }
    }

    private void receiveLayout(final BluetoothSocket client) {
        // A silent client must not hold the only upload slot: hang up after 15 s whatever happens.
        Thread watchdog = new Thread(new Runnable() { public void run() { if (pause(15000)) close(client); } }, "g70-bt-layout-timeout");
        watchdog.setDaemon(true);
        watchdog.start();
        try {
            InputStream in = client.getInputStream();
            String text = LayoutUpload.read(in, CustomLayout.MAX_BYTES), reply;
            try { CustomStore.install(this, text); reply = "OK"; }
            catch (IllegalArgumentException invalid) { reply = "ERR " + invalid.getMessage(); }
            client.getOutputStream().write((reply + "\n").getBytes("UTF-8"));
            client.getOutputStream().flush();
            Log.i(TAG, "layout upload: " + reply);
            while (in.read() >= 0) { } // Let the phone read the answer and hang up first.
        } catch (IOException failed) {
            Log.w(TAG, "layout upload: " + failed.getMessage());
        } finally {
            close(client);
            watchdog.interrupt();
        }
    }

    private void export(final BluetoothSocket client) {
        final ExportPipe pipe = new ExportPipe(64);
        current = pipe;
        Thread writer = new Thread(new Runnable() { public void run() {
            try { pipe.drainTo(client.getOutputStream()); } catch (IOException gone) { pipe.close(); }
        } }, "g70-bt-write");
        Thread watcher = new Thread(new Runnable() { public void run() {
            // Only detects the phone hanging up; the bytes are never interpreted.
            try { InputStream in = client.getInputStream(); byte[] b = new byte[64]; while (in.read(b) >= 0) { } }
            catch (IOException gone) { }
            finally { pipe.close(); }
        } }, "g70-bt-watch");
        writer.setDaemon(true); watcher.setDaemon(true);
        writer.start(); watcher.start();
        byte[] buffer = new byte[4096];
        while (running && pipe.isOpen()) {
            LocalSocket hscan = new LocalSocket();
            try {
                hscan.connect(new LocalSocketAddress("hscan_mux", LocalSocketAddress.Namespace.ABSTRACT));
                hscan.setSoTimeout(500); // API17 needs connect before setting options.
                InputStream in = hscan.getInputStream();
                while (running && pipe.isOpen()) {
                    int n;
                    try { n = in.read(buffer); } catch (SocketTimeoutException idle) { continue; }
                    if (n < 0) break;
                    if (n > 0) pipe.offer(buffer, n);
                }
            } catch (IOException unavailable) {
                // Ignition off or hscand restarting: keep the phone connected and retry.
            } finally { close(hscan); }
            if (running && pipe.isOpen() && !pause(2000)) break;
        }
        pipe.close();
        close(client);
        current = null;
        Log.i(TAG, "client gone, dropped chunks " + pipe.dropped());
    }

    private static boolean pause(long ms) {
        try { Thread.sleep(ms); return true; } catch (InterruptedException stopped) { return false; }
    }

    private static void close(Closeable c) {
        if (c != null) try { c.close(); } catch (IOException ignored) { }
    }

    /** LocalSocket is Closeable only from API 17; the release build compiles against API 16. */
    private static void close(LocalSocket socket) {
        if (socket != null) try { socket.close(); } catch (IOException ignored) { }
    }
}
