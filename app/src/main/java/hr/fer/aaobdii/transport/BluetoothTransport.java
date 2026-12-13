package hr.fer.aaobdii.transport;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.os.SystemClock;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

@SuppressLint("MissingPermission")
public final class BluetoothTransport implements ObdTransport {
    private static final UUID SERIAL_PORT = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    private static final int ATTEMPTS = 3;
    private static final long SETTLE_MS = 500;

    private final BluetoothDevice device;
    private final String name;
    private volatile BluetoothSocket socket;
    private volatile boolean closed;

    public BluetoothTransport(BluetoothDevice device, String name) {
        this.device = device;
        this.name = name;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public void connect(int timeoutMs) throws IOException {
        long deadline = SystemClock.elapsedRealtime() + timeoutMs;
        IOException last = timeout(timeoutMs);
        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            long left = deadline - SystemClock.elapsedRealtime();
            if (closed || left <= 0) {
                break;
            }
            try {
                BluetoothSocket candidate = create(attempt);
                socket = candidate;
                open(candidate, left);
                SystemClock.sleep(SETTLE_MS);
                return;
            } catch (IOException e) {
                last = e;
                closeQuietly(socket);
            } catch (SecurityException e) {
                throw new IOException("nedostaje dopuštenje za Bluetooth");
            }
        }
        throw closed ? new IOException("spajanje je otkazano") : last;
    }

    @Override
    public InputStream getInputStream() throws IOException {
        return connectedSocket().getInputStream();
    }

    @Override
    public OutputStream getOutputStream() throws IOException {
        return connectedSocket().getOutputStream();
    }

    @Override
    public void close() {
        closed = true;
        closeQuietly(socket);
    }

    private BluetoothSocket create(int attempt) throws IOException {
        if (attempt == 0) {
            return device.createInsecureRfcommSocketToServiceRecord(SERIAL_PORT);
        }
        if (attempt == 1) {
            return device.createRfcommSocketToServiceRecord(SERIAL_PORT);
        }
        try {
            Method method = device.getClass().getMethod("createRfcommSocket", int.class);
            return (BluetoothSocket) method.invoke(device, 1);
        } catch (Exception e) {
            throw new IOException("RFCOMM kanal 1 nije dostupan");
        }
    }

    private void open(final BluetoothSocket candidate, final long timeoutMs) throws IOException {
        final CountDownLatch done = new CountDownLatch(1);
        final AtomicBoolean expired = new AtomicBoolean();
        Thread watchdog = new Thread(() -> {
            try {
                if (!done.await(timeoutMs, TimeUnit.MILLISECONDS)) {
                    expired.set(true);
                    closeQuietly(candidate);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        watchdog.start();
        try {
            candidate.connect();
        } catch (IOException e) {
            throw expired.get() ? timeout(timeoutMs) : e;
        } finally {
            done.countDown();
        }
        if (expired.get()) {
            throw timeout(timeoutMs);
        }
    }

    private BluetoothSocket connectedSocket() throws IOException {
        BluetoothSocket current = socket;
        if (current == null || closed) {
            throw new IOException("nije spojeno");
        }
        return current;
    }

    private static IOException timeout(long timeoutMs) {
        return new IOException("nema odgovora unutar " + Math.max(1, timeoutMs / 1000) + " s");
    }

    private static void closeQuietly(Closeable closeable) {
        if (closeable == null) {
            return;
        }
        try {
            closeable.close();
        } catch (IOException ignored) {
        }
    }
}
