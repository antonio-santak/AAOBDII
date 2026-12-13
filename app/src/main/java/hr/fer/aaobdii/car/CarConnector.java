package hr.fer.aaobdii.car;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.Context;

import hr.fer.aaobdii.ObdManager;
import hr.fer.aaobdii.ObdPreferences;
import hr.fer.aaobdii.transport.BluetoothHelper;
import hr.fer.aaobdii.transport.BluetoothTransport;

/**
 * Starts the OBD connection from the car without any phone UI: it reuses the adapter
 * the user picked in MainActivity. Picking or pairing a new adapter stays a phone task.
 */
final class CarConnector {
    enum Outcome { STARTED, ALREADY_CONNECTED, NO_PERMISSION, NO_BLUETOOTH, BLUETOOTH_OFF, NO_ADAPTER }

    private CarConnector() {
    }

    @SuppressLint("MissingPermission")
    static Outcome connectSaved(Context context) {
        ObdManager obd = ObdManager.get(context);
        if (obd.getState() != ObdManager.State.DISCONNECTED) {
            return Outcome.ALREADY_CONNECTED;
        }
        BluetoothAdapter adapter = BluetoothHelper.adapter(context);
        if (adapter == null) {
            return Outcome.NO_BLUETOOTH;
        }
        if (!BluetoothHelper.hasPermission(context)) {
            return Outcome.NO_PERMISSION;
        }
        if (!adapter.isEnabled()) {
            return Outcome.BLUETOOTH_OFF;
        }
        String address = ObdPreferences.savedAddress(context);
        BluetoothDevice device = address == null
                ? BluetoothHelper.likelyAdapter(adapter)
                : BluetoothHelper.find(adapter, address);
        if (device == null) {
            return Outcome.NO_ADAPTER;
        }
        obd.setProtocol(ObdPreferences.protocol(context));
        obd.connect(new BluetoothTransport(device, BluetoothHelper.name(device)));
        return Outcome.STARTED;
    }
}
