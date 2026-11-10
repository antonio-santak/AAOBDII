package hr.fer.aaobdii.transport;

import android.Manifest;
import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@SuppressLint("MissingPermission")
public final class BluetoothHelper {
    private static final String[] OBD_NAMES = {
            "OBD", "ELM327", "ELM 327", "V-LINK", "VLINK", "VGATE", "ICAR",
            "VEEPEAK", "KONNWEI", "CARISTA", "KIWI", "VIECAR", "BAFX"
    };

    private BluetoothHelper() {
    }

    @SuppressWarnings("deprecation")
    public static BluetoothAdapter adapter(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR2) {
            BluetoothManager manager = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
            return manager == null ? null : manager.getAdapter();
        }
        return BluetoothAdapter.getDefaultAdapter();
    }

    public static boolean hasPermission(Context context) {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                || context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
    }

    public static void stopDiscovery(BluetoothAdapter adapter) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return;
        }
        try {
            adapter.cancelDiscovery();
        } catch (SecurityException ignored) {
        }
    }

    public static String name(BluetoothDevice device) {
        String name = null;
        try {
            name = device.getName();
        } catch (SecurityException ignored) {
        }
        return name == null || name.trim().isEmpty() ? device.getAddress() : name.trim();
    }

    public static boolean looksLikeObd(String name) {
        String upper = name.toUpperCase(Locale.US);
        for (String hint : OBD_NAMES) {
            if (upper.contains(hint)) {
                return true;
            }
        }
        return false;
    }

    public static List<BluetoothDevice> paired(BluetoothAdapter adapter) {
        List<BluetoothDevice> devices = new ArrayList<>();
        try {
            Set<BluetoothDevice> bonded = adapter.getBondedDevices();
            if (bonded != null) {
                devices.addAll(bonded);
            }
        } catch (SecurityException ignored) {
        }
        Collections.sort(devices, (a, b) -> {
            boolean obdA = looksLikeObd(name(a));
            boolean obdB = looksLikeObd(name(b));
            if (obdA != obdB) {
                return obdA ? -1 : 1;
            }
            return name(a).compareToIgnoreCase(name(b));
        });
        return devices;
    }

    public static BluetoothDevice find(BluetoothAdapter adapter, String address) {
        for (BluetoothDevice device : paired(adapter)) {
            if (device.getAddress().equalsIgnoreCase(address)) {
                return device;
            }
        }
        return null;
    }

    public static BluetoothDevice likelyAdapter(BluetoothAdapter adapter) {
        BluetoothDevice found = null;
        for (BluetoothDevice device : paired(adapter)) {
            if (looksLikeObd(name(device))) {
                if (found != null) {
                    return null;
                }
                found = device;
            }
        }
        return found;
    }
}
