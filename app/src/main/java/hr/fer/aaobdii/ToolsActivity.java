package hr.fer.aaobdii;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.MenuItem;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import hr.fer.aaobdii.obd.AdapterInfo;
import hr.fer.aaobdii.obd.ObdResult;
import hr.fer.aaobdii.obd.Reading;
import hr.fer.aaobdii.ui.Views;

import java.io.IOException;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class ToolsActivity extends Activity implements ObdManager.Listener {
    private static final int REQUEST_EXPORT = 3;
    private static final int MAX_SHARE_CHARS = 200000;
    private static final int ERROR_COLOR = 0xFFFF7A7A;

    private ObdManager obd;
    private ConnectionFlow flow;
    private TextView statusView;
    private TextView adapterView;
    private TextView vehicleView;
    private TextView resultTitleView;
    private TextView resultView;
    private Button connectButton;
    private Button liveButton;
    private EditText requestInput;
    private EditText filterInput;
    private ColorStateList normalColor;
    private int[] vehicleButtons;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_tools);
        setActionBar(findViewById(R.id.toolbar));
        getActionBar().setDisplayHomeAsUpEnabled(true);
        obd = ObdManager.get(this);
        flow = new ConnectionFlow(this);
        statusView = findViewById(R.id.status);
        adapterView = findViewById(R.id.adapter);
        vehicleView = findViewById(R.id.vehicle);
        resultTitleView = findViewById(R.id.result_title);
        resultView = findViewById(R.id.result);
        connectButton = findViewById(R.id.connect);
        liveButton = findViewById(R.id.live);
        requestInput = findViewById(R.id.request);
        filterInput = findViewById(R.id.filter);
        normalColor = statusView.getTextColors();
        vehicleButtons = new int[] {
                R.id.adapter_info, R.id.vehicle_info, R.id.supported_pids, R.id.read_data,
                R.id.live, R.id.trouble_codes, R.id.send
        };
        Views.applyWindowInsets(findViewById(R.id.root));
        onClick(R.id.select_adapter, view -> flow.pick());
        onClick(R.id.connect, view -> toggleConnection());
        onClick(R.id.adapter_info, view -> obd.requestAdapterInfo());
        onClick(R.id.vehicle_info, view -> obd.requestVehicleInfo());
        onClick(R.id.supported_pids, view -> obd.requestSupportedPids());
        onClick(R.id.read_data, view -> obd.requestAllData());
        onClick(R.id.live, view -> toggleLive());
        onClick(R.id.live_pids, view -> startActivity(new Intent(this, ChooseDataActivity.class)));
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
    }

    @Override
    protected void onStart() {
        super.onStart();
        obd.addListener(this);
        LiveScreens.shown(this);
        onObdUpdate();
    }

    @Override
    protected void onStop() {
        obd.removeListener(this);
        LiveScreens.hidden(this, this);
        super.onStop();
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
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
                : getString(R.string.vehicle_line, protocol + ", podržanih PID-ova: " + obd.getSupportedPids().size()));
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
        flow.onRequestPermissionsResult(requestCode, grantResults);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (flow.onActivityResult(requestCode, resultCode)) {
            return;
        }
        if (requestCode == REQUEST_EXPORT && resultCode == RESULT_OK && data != null && data.getData() != null) {
            writeCsv(data.getData());
        }
    }

    private void onClick(int id, View.OnClickListener listener) {
        findViewById(id).setOnClickListener(listener);
    }

    private void toggleConnection() {
        if (obd.getState() == ObdManager.State.DISCONNECTED) {
            flow.connect();
        } else {
            obd.disconnect();
        }
    }

    private void toggleLive() {
        if (obd.isLive()) {
            obd.stopLive();
            return;
        }
        obd.startLive(ObdPreferences.livePids(this), ObdPreferences.liveInterval(this));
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
                text.append("— ").append(group).append(" —\n");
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
        flow.open(Intent.createChooser(share, getString(R.string.export)));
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
                throw new IOException("datoteku nije moguće otvoriti");
            }
            out.write(csv.getBytes("UTF-8"));
            Toast.makeText(this, getString(R.string.export_done, obd.getExportRowCount()), Toast.LENGTH_LONG).show();
        } catch (IOException | SecurityException e) {
            flow.showError(getString(R.string.error_export, e.getMessage()), false);
        } finally {
            if (out != null) {
                try {
                    out.close();
                } catch (IOException ignored) {
                }
            }
        }
    }
}
