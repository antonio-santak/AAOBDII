package hr.fer.aaobdii;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;

import hr.fer.aaobdii.ui.Metric;
import hr.fer.aaobdii.ui.Metrics;
import hr.fer.aaobdii.ui.Views;

import java.util.ArrayList;
import java.util.List;

public class SettingsActivity extends Activity implements ObdManager.Listener {
    private static final long[] INTERVALS = {250, 500, 1000, 2000, 5000};

    private ObdManager obd;
    private ConnectionFlow flow;
    private TextView dataSummary;
    private TextView intervalSummary;
    private TextView adapterSummary;
    private TextView protocolSummary;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        setActionBar(findViewById(R.id.toolbar));
        getActionBar().setDisplayHomeAsUpEnabled(true);
        obd = ObdManager.get(this);
        flow = new ConnectionFlow(this);
        dataSummary = findViewById(R.id.data_summary);
        intervalSummary = findViewById(R.id.interval_summary);
        adapterSummary = findViewById(R.id.adapter_summary);
        protocolSummary = findViewById(R.id.protocol_summary);
        Views.applyWindowInsets(findViewById(R.id.root));
        onClick(R.id.setting_data, view -> startActivity(new Intent(this, ChooseDataActivity.class)));
        onClick(R.id.setting_interval, view -> chooseInterval());
        onClick(R.id.setting_adapter, view -> flow.pick());
        onClick(R.id.setting_protocol, view -> chooseProtocol());
        onClick(R.id.setting_tools, view -> startActivity(new Intent(this, ToolsActivity.class)));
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
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    public void onObdUpdate() {
        List<String> names = new ArrayList<>();
        for (Metric metric : Metrics.of(ObdPreferences.livePids(this))) {
            names.add(metric.pid.name);
        }
        dataSummary.setText(getString(R.string.data_summary, names.size(), TextUtils.join(", ", names)));
        intervalSummary.setText(getString(R.string.interval_summary, intervalLabel(ObdPreferences.liveInterval(this))));
        String address = ObdPreferences.savedAddress(this);
        String name = ObdPreferences.savedName(this);
        if (address == null) {
            adapterSummary.setText(R.string.adapter_not_selected);
        } else if (name == null) {
            adapterSummary.setText(address);
        } else {
            adapterSummary.setText(getString(R.string.adapter_summary, name, address));
        }
        protocolSummary.setText(protocols()[protocolIndex()]);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        flow.onRequestPermissionsResult(requestCode, grantResults);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        flow.onActivityResult(requestCode, resultCode);
    }

    private void onClick(int id, View.OnClickListener listener) {
        findViewById(id).setOnClickListener(listener);
    }

    private void chooseInterval() {
        long current = ObdPreferences.liveInterval(this);
        String[] labels = new String[INTERVALS.length];
        int checked = -1;
        for (int i = 0; i < INTERVALS.length; i++) {
            labels[i] = intervalLabel(INTERVALS[i]);
            if (INTERVALS[i] == current) {
                checked = i;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.update_interval)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    ObdPreferences.saveInterval(this, INTERVALS[which]);
                    if (obd.isLive()) {
                        obd.startLive(ObdPreferences.livePids(this), INTERVALS[which]);
                    }
                    dialog.dismiss();
                    onObdUpdate();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void chooseProtocol() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.protocol)
                .setSingleChoiceItems(protocols(), protocolIndex(), (dialog, which) -> {
                    ObdPreferences.saveProtocol(this, which);
                    obd.setProtocol(which);
                    dialog.dismiss();
                    onObdUpdate();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private String[] protocols() {
        return getResources().getStringArray(R.array.protocols);
    }

    private int protocolIndex() {
        return Math.max(0, Math.min(protocols().length - 1, ObdPreferences.protocol(this)));
    }

    private String intervalLabel(long ms) {
        if (ms % 1000 == 0) {
            return getString(R.string.unit_seconds, ms / 1000);
        }
        return getString(R.string.unit_milliseconds, ms);
    }
}
