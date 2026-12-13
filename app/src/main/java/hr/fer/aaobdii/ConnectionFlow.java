package hr.fer.aaobdii;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

import hr.fer.aaobdii.transport.BluetoothHelper;
import hr.fer.aaobdii.transport.BluetoothTransport;

import java.util.List;

final class ConnectionFlow {
    private static final int REQUEST_PERMISSION = 1;
    private static final int REQUEST_ENABLE_BLUETOOTH = 2;
    private static final int ACTION_CONNECT = 1;
    private static final int ACTION_PICK = 2;

    private final Activity activity;
    private final ObdManager obd;
    private int pendingAction;

    ConnectionFlow(Activity activity) {
        this.activity = activity;
        obd = ObdManager.get(activity);
    }

    void connect() {
        withBluetooth(ACTION_CONNECT);
    }

    void pick() {
        withBluetooth(ACTION_PICK);
    }

    void onRequestPermissionsResult(int requestCode, int[] grantResults) {
        if (requestCode != REQUEST_PERMISSION) {
            return;
        }
        if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            withBluetooth(pendingAction);
        } else {
            showError(activity.getString(R.string.error_permission), true);
        }
    }

    boolean onActivityResult(int requestCode, int resultCode) {
        if (requestCode != REQUEST_ENABLE_BLUETOOTH) {
            return false;
        }
        if (resultCode == Activity.RESULT_OK) {
            withBluetooth(pendingAction);
        } else {
            showError(activity.getString(R.string.error_bluetooth_off), false);
        }
        return true;
    }

    void showError(String text, boolean offerSettings) {
        AlertDialog.Builder builder = new AlertDialog.Builder(activity)
                .setTitle(R.string.error)
                .setMessage(text)
                .setPositiveButton(R.string.ok, null);
        if (offerSettings) {
            builder.setNeutralButton(R.string.app_settings, (dialog, which) -> openAppSettings());
        }
        builder.show();
    }

    void open(Intent intent) {
        try {
            activity.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(activity, R.string.error_open, Toast.LENGTH_LONG).show();
        }
    }

    @SuppressLint("MissingPermission")
    private void withBluetooth(int action) {
        BluetoothAdapter adapter = BluetoothHelper.adapter(activity);
        if (adapter == null) {
            showError(activity.getString(R.string.error_no_bluetooth), false);
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && activity.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            pendingAction = action;
            activity.requestPermissions(new String[] {Manifest.permission.BLUETOOTH_CONNECT}, REQUEST_PERMISSION);
            return;
        }
        if (!adapter.isEnabled()) {
            pendingAction = action;
            requestBluetoothOn();
            return;
        }
        if (action == ACTION_PICK) {
            pickAdapter(adapter);
        } else {
            connectSaved(adapter);
        }
    }

    @SuppressLint("MissingPermission")
    private void requestBluetoothOn() {
        try {
            activity.startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE), REQUEST_ENABLE_BLUETOOTH);
        } catch (ActivityNotFoundException | SecurityException e) {
            showError(activity.getString(R.string.error_bluetooth_off), false);
        }
    }

    private void connectSaved(BluetoothAdapter adapter) {
        String address = ObdPreferences.savedAddress(activity);
        BluetoothDevice device = address == null
                ? BluetoothHelper.likelyAdapter(adapter)
                : BluetoothHelper.find(adapter, address);
        if (device == null) {
            pickAdapter(adapter);
        } else {
            connect(adapter, device);
        }
    }

    private void pickAdapter(final BluetoothAdapter adapter) {
        final List<BluetoothDevice> devices = BluetoothHelper.paired(adapter);
        if (devices.isEmpty()) {
            new AlertDialog.Builder(activity)
                    .setTitle(R.string.select_adapter)
                    .setMessage(R.string.no_paired_devices)
                    .setPositiveButton(R.string.bluetooth_settings, (dialog, which) -> openBluetoothSettings())
                    .setNegativeButton(R.string.cancel, null)
                    .show();
            return;
        }
        String[] labels = new String[devices.size() + 1];
        for (int i = 0; i < devices.size(); i++) {
            BluetoothDevice device = devices.get(i);
            String name = BluetoothHelper.name(device);
            labels[i] = name + (BluetoothHelper.looksLikeObd(name) ? "  [OBD]" : "") + "\n" + device.getAddress();
        }
        labels[devices.size()] = activity.getString(R.string.pair_new_adapter);
        new AlertDialog.Builder(activity)
                .setTitle(R.string.select_adapter)
                .setItems(labels, (dialog, which) -> {
                    if (which == devices.size()) {
                        openBluetoothSettings();
                    } else {
                        connect(adapter, devices.get(which));
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void connect(BluetoothAdapter adapter, BluetoothDevice device) {
        String name = BluetoothHelper.name(device);
        ObdPreferences.saveAdapter(activity, device.getAddress(), name);
        BluetoothHelper.stopDiscovery(adapter);
        obd.setProtocol(ObdPreferences.protocol(activity));
        obd.connect(new BluetoothTransport(device, name));
    }

    private void openAppSettings() {
        open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", activity.getPackageName(), null)));
    }

    private void openBluetoothSettings() {
        open(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
    }
}
