package hr.fer.aaobdii;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import hr.fer.aaobdii.obd.AdapterInfo;
import hr.fer.aaobdii.obd.ObdResult;
import hr.fer.aaobdii.obd.Pid;
import hr.fer.aaobdii.obd.Pids;
import hr.fer.aaobdii.obd.Reading;
import hr.fer.aaobdii.transport.BluetoothHelper;
import hr.fer.aaobdii.transport.BluetoothTransport;

import java.io.IOException;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends Activity implements ObdManager.Listener {
    private static final int REQUEST_PERMISSION = 1;
    private static final int REQUEST_ENABLE_BLUETOOTH = 2;
    private static final int REQUEST_EXPORT = 3;
    private static final int ACTION_CONNECT = 1;
    private static final int ACTION_PICK = 2;
    private static final int MAX_SHARE_CHARS = 200000;
    private static final int ERROR_COLOR = 0xFFFF7A7A;
    private static final String PREFERENCES = "aaobdii";
    private static final String KEY_ADDRESS = "device_address";
    private static final String KEY_PROTOCOL = "protocol";
    private static final String KEY_INTERVAL = "interval_ms";
    private static final String KEY_LIVE_PIDS = "live_pids";

    private ObdManager obd;
    private SharedPreferences preferences;
    private TextView statusView;
    private TextView adapterView;
    private TextView vehicleView;
    private TextView resultTitleView;
    private TextView resultView;
    private Button connectButton;
    private Button liveButton;
    private EditText requestInput;
    private EditText intervalInput;
    private EditText filterInput;
    private ColorStateList normalColor;
    private int[] vehicleButtons;
    private int pendingAction;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        obd = ObdManager.get(this);
        preferences = getSharedPreferences(PREFERENCES, MODE_PRIVATE);
        statusView = findViewById(R.id.status);
        adapterView = findViewById(R.id.adapter);
        vehicleView = findViewById(R.id.vehicle);
        resultTitleView = findViewById(R.id.result_title);
        resultView = findViewById(R.id.result);
        connectButton = findViewById(R.id.connect);
        liveButton = findViewById(R.id.live);
        requestInput = findViewById(R.id.request);
        intervalInput = findViewById(R.id.interval);
        filterInput = findViewById(R.id.filter);
        normalColor = statusView.getTextColors();
        vehicleButtons = new int[] {
                R.id.adapter_info, R.id.vehicle_info, R.id.supported_pids, R.id.read_data,
                R.id.live, R.id.trouble_codes, R.id.send
        };
        applyWindowInsets();
        onClick(R.id.select_adapter, view -> withBluetooth(ACTION_PICK));
        onClick(R.id.connect, view -> toggleConnection());
        onClick(R.id.adapter_info, view -> obd.requestAdapterInfo());
        onClick(R.id.vehicle_info, view -> obd.requestVehicleInfo());
        onClick(R.id.supported_pids, view -> obd.requestSupportedPids());
        onClick(R.id.read_data, view -> obd.requestAllData());
        onClick(R.id.live, view -> toggleLive());
        onClick(R.id.live_pids, view -> chooseLivePids());
        onClick(R.id.trouble_codes, view -> obd.requestTroubleCodes());
        onClick(R.id.log, view -> obd.showLog());
        onClick(R.id.export, view -> export());
        onClick(R.id.send, view -> obd.requestRaw(requestInput.getText().toString()));
        filterInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable text) {
                renderResult();
            }
        });
        intervalInput.setText(String.valueOf(preferences.getLong(KEY_INTERVAL, ObdManager.DEFAULT_INTERVAL_MS)));
        setupProtocolSpinner();
        if (savedInstanceState == null && obd.getState() == ObdManager.State.DISCONNECTED) {
            withBluetooth(ACTION_CONNECT);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        obd.addListener(this);
        onObdUpdate();
    }

    @Override
    protected void onStop() {
        obd.removeListener(this);
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        if (isFinishing()) {
            obd.disconnect();
        }
        super.onDestroy();
    }

    @Override
    public void onObdUpdate() {
        ObdManager.State state = obd.getState();
        String[] states = getResources().getStringArray(R.array.states);
        statusView.setText(getString(R.string.status_line, states[state.ordinal()], obd.getMessage()));
        if (obd.isError()) {
            statusView.setTextColor(ERROR_COLOR);
        } else {
            statusView.setTextColor(normalColor);
        }
        AdapterInfo info = obd.getAdapterInfo();
        String device = obd.getDeviceName().isEmpty() ? getString(R.string.none) : obd.getDeviceName();
        adapterView.setText(getString(R.string.adapter_line, info == null ? device : device + ", " + info.summary()));
        String protocol = obd.getProtocolName();
        vehicleView.setText(protocol.isEmpty()
                ? getString(R.string.vehicle_line, getString(R.string.none))
                : getString(R.string.vehicle_line, protocol + ", " + obd.getSupportedPids().size() + " supported PIDs"));
        connectButton.setText(state == ObdManager.State.DISCONNECTED ? R.string.connect : R.string.disconnect);
        liveButton.setText(obd.isLive() ? R.string.stop_live : R.string.start_live);
        for (int id : vehicleButtons) {
            findViewById(id).setEnabled(obd.isConnected());
        }
        if (obd.isLive()) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
        renderResult();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        if (requestCode != REQUEST_PERMISSION) {
            return;
        }
        if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            withBluetooth(pendingAction);
        } else {
            showError(getString(R.string.error_permission), true);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_ENABLE_BLUETOOTH) {
            if (resultCode == RESULT_OK) {
                withBluetooth(pendingAction);
            } else {
                showError(getString(R.string.error_bluetooth_off), false);
            }
        } else if (requestCode == REQUEST_EXPORT && resultCode == RESULT_OK && data != null && data.getData() != null) {
            writeCsv(data.getData());
        }
    }

    private void onClick(int id, View.OnClickListener listener) {
        findViewById(id).setOnClickListener(listener);
    }

    private void setupProtocolSpinner() {
        Spinner spinner = findViewById(R.id.protocol);
        int saved = Math.max(0, Math.min(spinner.getCount() - 1, preferences.getInt(KEY_PROTOCOL, 0)));
        spinner.setSelection(saved);
        obd.setProtocol(saved);
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                preferences.edit().putInt(KEY_PROTOCOL, position).apply();
                obd.setProtocol(position);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
    }

    private void toggleConnection() {
        if (obd.getState() == ObdManager.State.DISCONNECTED) {
            withBluetooth(ACTION_CONNECT);
        } else {
            obd.disconnect();
        }
    }

    @SuppressLint("MissingPermission")
    private void withBluetooth(int action) {
        BluetoothAdapter adapter = BluetoothHelper.adapter(this);
        if (adapter == null) {
            showError(getString(R.string.error_no_bluetooth), false);
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            pendingAction = action;
            requestPermissions(new String[] {Manifest.permission.BLUETOOTH_CONNECT}, REQUEST_PERMISSION);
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
            startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE), REQUEST_ENABLE_BLUETOOTH);
        } catch (ActivityNotFoundException | SecurityException e) {
            showError(getString(R.string.error_bluetooth_off), false);
        }
    }

    private void connectSaved(BluetoothAdapter adapter) {
        String address = preferences.getString(KEY_ADDRESS, null);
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
            new AlertDialog.Builder(this)
                    .setTitle(R.string.select_adapter)
                    .setMessage(R.string.no_paired_devices)
                    .setPositiveButton(R.string.bluetooth_settings, (dialog, which) -> openBluetoothSettings())
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
            return;
        }
        String[] labels = new String[devices.size() + 1];
        for (int i = 0; i < devices.size(); i++) {
            BluetoothDevice device = devices.get(i);
            String name = BluetoothHelper.name(device);
            labels[i] = name + (BluetoothHelper.looksLikeObd(name) ? "  [OBD]" : "") + "\n" + device.getAddress();
        }
        labels[devices.size()] = getString(R.string.pair_new_adapter);
        new AlertDialog.Builder(this)
                .setTitle(R.string.select_adapter)
                .setItems(labels, (dialog, which) -> {
                    if (which == devices.size()) {
                        openBluetoothSettings();
                    } else {
                        connect(adapter, devices.get(which));
                    }
                })
                .show();
    }

    private void connect(BluetoothAdapter adapter, BluetoothDevice device) {
        preferences.edit().putString(KEY_ADDRESS, device.getAddress()).apply();
        BluetoothHelper.stopDiscovery(adapter);
        obd.connect(new BluetoothTransport(device, BluetoothHelper.name(device)));
    }

    private void toggleLive() {
        if (obd.isLive()) {
            obd.stopLive();
            return;
        }
        long interval = interval();
        preferences.edit().putLong(KEY_INTERVAL, interval).apply();
        obd.startLive(livePids(), interval);
    }

    private long interval() {
        try {
            long value = Long.parseLong(intervalInput.getText().toString().trim());
            return Math.max(ObdManager.MIN_INTERVAL_MS, Math.min(ObdManager.MAX_INTERVAL_MS, value));
        } catch (NumberFormatException e) {
            return ObdManager.DEFAULT_INTERVAL_MS;
        }
    }

    private List<Integer> livePids() {
        List<Integer> ids = new ArrayList<>();
        String saved = preferences.getString(KEY_LIVE_PIDS, null);
        if (saved == null) {
            for (int id : Pids.LIVE_DEFAULT) {
                ids.add(id);
            }
            return ids;
        }
        for (String part : saved.split(",")) {
            if (part.matches("[0-9A-F]{2}")) {
                ids.add(Integer.parseInt(part, 16));
            }
        }
        return ids;
    }

    private void chooseLivePids() {
        final List<Pid> options = new ArrayList<>();
        Set<Integer> supported = obd.getSupportedPids();
        for (Pid pid : Pids.all()) {
            if (pid.isNumeric() && (supported.isEmpty() || supported.contains(pid.id))) {
                options.add(pid);
            }
        }
        List<Integer> selected = livePids();
        String[] labels = new String[options.size()];
        final boolean[] checked = new boolean[options.size()];
        for (int i = 0; i < options.size(); i++) {
            Pid pid = options.get(i);
            labels[i] = pid.group + ": " + pid.label();
            checked[i] = selected.contains(pid.id);
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.live_pids)
                .setMultiChoiceItems(labels, checked, (dialog, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> saveLivePids(options, checked))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void saveLivePids(List<Pid> options, boolean[] checked) {
        StringBuilder ids = new StringBuilder();
        for (int i = 0; i < options.size(); i++) {
            if (checked[i]) {
                if (ids.length() > 0) {
                    ids.append(',');
                }
                ids.append(String.format(Locale.US, "%02X", options.get(i).id));
            }
        }
        preferences.edit().putString(KEY_LIVE_PIDS, ids.toString()).apply();
        if (obd.isLive()) {
            obd.startLive(livePids(), interval());
        }
    }

    private void renderResult() {
        ObdResult result = obd.getResult();
        String filter = filterInput.getText().toString().trim().toLowerCase(Locale.US);
        StringBuilder text = new StringBuilder();
        String group = null;
        int shown = 0;
        for (Reading reading : result.readings) {
            if (!filter.isEmpty() && !reading.matches(filter)) {
                continue;
            }
            if (!reading.group.equals(group)) {
                group = reading.group;
                if (text.length() > 0) {
                    text.append('\n');
                }
                text.append("\u2014 ").append(group).append(" \u2014\n");
            }
            text.append(reading.line()).append('\n');
            shown++;
        }
        if (shown == 0) {
            text.append(getString(result.readings.isEmpty() ? R.string.no_results : R.string.no_match));
        }
        resultTitleView.setText(result.note == null ? result.title : result.title + ", " + result.note);
        resultView.setText(text);
    }

    private void export() {
        String csv = obd.exportCsv();
        if (csv == null) {
            Toast.makeText(this, R.string.nothing_to_export, Toast.LENGTH_LONG).show();
            return;
        }
        String name = "aaobdii_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".csv";
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("text/csv");
            intent.putExtra(Intent.EXTRA_TITLE, name);
            try {
                startActivityForResult(intent, REQUEST_EXPORT);
                return;
            } catch (ActivityNotFoundException ignored) {
            }
        }
        Intent share = new Intent(Intent.ACTION_SEND);
        share.setType("text/plain");
        share.putExtra(Intent.EXTRA_SUBJECT, name);
        share.putExtra(Intent.EXTRA_TEXT, csv.length() > MAX_SHARE_CHARS ? csv.substring(0, MAX_SHARE_CHARS) : csv);
        open(Intent.createChooser(share, getString(R.string.export)));
    }

    private void writeCsv(Uri uri) {
        String csv = obd.exportCsv();
        if (csv == null) {
            return;
        }
        OutputStream out = null;
        try {
            out = getContentResolver().openOutputStream(uri);
            if (out == null) {
                throw new IOException("the file could not be opened");
            }
            out.write(csv.getBytes("UTF-8"));
            Toast.makeText(this, getString(R.string.export_done, obd.getExportRowCount()), Toast.LENGTH_LONG).show();
        } catch (IOException | SecurityException e) {
            showError(getString(R.string.error_export, e.getMessage()), false);
        } finally {
            if (out != null) {
                try {
                    out.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    private void showError(String text, boolean offerSettings) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(R.string.error)
                .setMessage(text)
                .setPositiveButton(android.R.string.ok, null);
        if (offerSettings) {
            builder.setNeutralButton(R.string.app_settings, (dialog, which) -> openAppSettings());
        }
        builder.show();
    }

    private void openAppSettings() {
        open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", getPackageName(), null)));
    }

    private void openBluetoothSettings() {
        open(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
    }

    private void open(Intent intent) {
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.error_open, Toast.LENGTH_LONG).show();
        }
    }

    private void applyWindowInsets() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return;
        }
        findViewById(R.id.root).setOnApplyWindowInsetsListener((view, insets) -> {
            Insets bars = insets.getInsets(WindowInsets.Type.systemBars()
                    | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
    }
}
