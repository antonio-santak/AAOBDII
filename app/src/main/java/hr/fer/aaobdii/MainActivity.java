package hr.fer.aaobdii;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Space;
import android.widget.TextView;

import hr.fer.aaobdii.car.ObdSession;
import hr.fer.aaobdii.obd.ObdResult;
import hr.fer.aaobdii.obd.Reading;
import hr.fer.aaobdii.ui.BarView;
import hr.fer.aaobdii.ui.DialView;
import hr.fer.aaobdii.ui.Metric;
import hr.fer.aaobdii.ui.Metrics;
import hr.fer.aaobdii.ui.Views;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class MainActivity extends Activity implements ObdManager.Listener {
    private static final int TILE_WIDTH_DP = 170;
    private static final int MIN_COLUMNS = 2;
    private static final int MAX_COLUMNS = 4;

    private final List<DialView> dials = new ArrayList<>();
    private final List<Tile> tiles = new ArrayList<>();
    private ObdManager obd;
    private ConnectionFlow flow;
    private TextView stateView;
    private TextView detailView;
    private Button actionButton;
    private LinearLayout content;
    private ColorStateList normalColor;
    private int errorColor;
    private String layout;
    private ObdManager.State shownState;
    private boolean liveRequested;
    private boolean paused;

    private static final class Tile {
        final Metric metric;
        final TextView value;
        final BarView bar;
        final ColorStateList normal;
        final int secondary;
        final int alert;

        Tile(Metric metric, View view) {
            this.metric = metric;
            value = view.findViewById(R.id.value);
            bar = view.findViewById(R.id.bar);
            normal = value.getTextColors();
            secondary = Views.color(view.getContext(), android.R.attr.textColorSecondary);
            alert = view.getContext().getColor(R.color.error);
            ((TextView) view.findViewById(R.id.name)).setText(metric.pid.name);
            ((TextView) view.findViewById(R.id.unit)).setText(metric.pid.unit);
            value.setText(Metrics.NO_VALUE);
            bar.setVisibility(metric.hasScale() ? View.VISIBLE : View.GONE);
        }

        void show(Reading reading, boolean stale) {
            double number = Metrics.number(reading);
            Metric.Level level = metric.level(number);
            value.setText(reading == null ? Metrics.NO_VALUE : reading.value);
            if (stale) {
                value.setTextColor(secondary);
            } else if (level == Metric.Level.ALERT) {
                value.setTextColor(alert);
            } else {
                value.setTextColor(normal);
            }
            if (metric.hasScale()) {
                bar.setValue(Double.isNaN(number) ? -1 : metric.fraction(number), level, stale);
            }
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        obd = ObdManager.get(this);
        if (!ObdPreferences.isSetupDone(this)) {
            startActivity(new Intent(this, ChooseDataActivity.class).putExtra(ChooseDataActivity.EXTRA_FIRST_RUN, true));
            finish();
            return;
        }
        setContentView(R.layout.activity_main);
        setActionBar(findViewById(R.id.toolbar));
        flow = new ConnectionFlow(this);
        stateView = findViewById(R.id.state);
        detailView = findViewById(R.id.detail);
        actionButton = findViewById(R.id.action);
        content = findViewById(R.id.content);
        normalColor = detailView.getTextColors();
        errorColor = getColor(R.color.error);
        Views.applyWindowInsets(findViewById(R.id.root));
        actionButton.setOnClickListener(view -> onAction());
        obd.setProtocol(ObdPreferences.protocol(this));
        if (savedInstanceState == null && obd.getState() == ObdManager.State.DISCONNECTED) {
            flow.connect();
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        obd.addListener(this);
        LiveScreens.shown(this);
        liveRequested = false;
        onObdUpdate();
    }

    @Override
    protected void onStop() {
        obd.removeListener(this);
        LiveScreens.hidden(this, this);
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        if (isFinishing() && flow != null && !ObdSession.isActive()) {
            obd.disconnect();
        }
        super.onDestroy();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.main, menu);
        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        menu.findItem(R.id.menu_disconnect).setVisible(obd.getState() != ObdManager.State.DISCONNECTED);
        return super.onPrepareOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.menu_data) {
            startActivity(new Intent(this, ChooseDataActivity.class));
        } else if (id == R.id.menu_tools) {
            startActivity(new Intent(this, ToolsActivity.class));
        } else if (id == R.id.menu_settings) {
            startActivity(new Intent(this, SettingsActivity.class));
        } else if (id == R.id.menu_disconnect) {
            obd.disconnect();
        } else {
            return super.onOptionsItemSelected(item);
        }
        return true;
    }

    @Override
    public void onObdUpdate() {
        ObdManager.State state = obd.getState();
        if (state != ObdManager.State.READY) {
            liveRequested = false;
        }
        if (state == ObdManager.State.DISCONNECTED) {
            paused = false;
        }
        if (state == ObdManager.State.READY && !obd.isLive() && !liveRequested && !paused) {
            liveRequested = true;
            startLive();
        }
        if (state != shownState) {
            shownState = state;
            invalidateOptionsMenu();
        }
        renderStatus();
        renderContent();
        if (obd.isLive()) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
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

    private void onAction() {
        ObdManager.State state = obd.getState();
        if (state == ObdManager.State.DISCONNECTED) {
            if (ObdPreferences.savedAddress(this) == null) {
                flow.pick();
            } else {
                flow.connect();
            }
        } else if (state == ObdManager.State.READY && obd.isLive()) {
            paused = true;
            obd.stopLive();
        } else if (state == ObdManager.State.READY || state == ObdManager.State.NO_VEHICLE) {
            paused = false;
            liveRequested = true;
            startLive();
        } else {
            obd.disconnect();
        }
    }

    private void startLive() {
        obd.startLive(ObdPreferences.livePids(this), ObdPreferences.liveInterval(this));
    }

    private void renderStatus() {
        ObdManager.State state = obd.getState();
        String title = getResources().getStringArray(R.array.states)[state.ordinal()];
        String detail = Views.sentence(obd.getMessage());
        int action;
        switch (state) {
            case CONNECTING:
            case INITIALIZING:
            case DETECTING:
                action = R.string.cancel;
                break;
            case NO_VEHICLE:
                action = R.string.retry;
                break;
            case READY:
                title = getString(obd.isLive() ? R.string.state_live : R.string.state_paused);
                ObdResult live = obd.getLiveResult();
                if (obd.isLive() && live != null && !obd.isError()) {
                    detail = Views.sentence(live.note);
                }
                action = obd.isLive() ? R.string.pause : R.string.resume;
                break;
            case DISCONNECTED:
            default:
                String address = ObdPreferences.savedAddress(this);
                if (address == null) {
                    action = R.string.select_adapter;
                    if (!obd.isError()) {
                        detail = getString(R.string.dashboard_no_adapter);
                    }
                } else {
                    action = R.string.connect;
                    if (!obd.isError()) {
                        String name = ObdPreferences.savedName(this);
                        detail = getString(R.string.adapter_line, name == null ? address : name);
                    }
                }
                break;
        }
        stateView.setText(title);
        detailView.setText(detail);
        if (obd.isError()) {
            detailView.setTextColor(errorColor);
        } else {
            detailView.setTextColor(normalColor);
        }
        actionButton.setText(action);
    }

    private void renderContent() {
        List<Integer> ids = ObdPreferences.livePids(this);
        Set<Integer> supported = obd.getSupportedPids();
        String key = ids + "/" + supported;
        if (!key.equals(layout)) {
            layout = key;
            build(Metrics.of(ids), supported);
        }
        Map<String, Reading> readings = Metrics.readings(obd.getLiveResult());
        boolean stale = !obd.isLive();
        for (DialView dial : dials) {
            dial.setReading(readings.get(dial.getMetric().pid.name), stale);
        }
        for (Tile tile : tiles) {
            tile.show(readings.get(tile.metric.pid.name), stale);
        }
    }

    private void build(List<Metric> selected, Set<Integer> supported) {
        content.removeAllViews();
        dials.clear();
        tiles.clear();
        List<Metric> shown = Metrics.available(selected, supported);
        LayoutInflater inflater = getLayoutInflater();
        LinearLayout dialRow = null;
        for (Metric metric : shown) {
            if (metric.style != Metric.Style.DIAL) {
                continue;
            }
            if (dialRow == null) {
                dialRow = row(MIN_COLUMNS);
                dialRow.setGravity(Gravity.CENTER_HORIZONTAL);
                content.addView(dialRow);
            }
            DialView dial = new DialView(this);
            dial.setMetric(metric);
            dialRow.addView(dial, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            dials.add(dial);
        }
        int columns = Math.max(MIN_COLUMNS, Math.min(MAX_COLUMNS,
                getResources().getConfiguration().screenWidthDp / TILE_WIDTH_DP));
        Metric.Group group = null;
        LinearLayout tileRow = null;
        for (Metric metric : shown) {
            if (metric.style == Metric.Style.DIAL) {
                continue;
            }
            if (metric.group != group) {
                group = metric.group;
                pad(tileRow, columns);
                TextView header = (TextView) inflater.inflate(R.layout.item_group, content, false);
                header.setText(group.title);
                content.addView(header);
                tileRow = null;
            }
            if (tileRow == null || tileRow.getChildCount() == columns) {
                tileRow = row(columns);
                content.addView(tileRow);
            }
            View view = inflater.inflate(R.layout.item_tile, tileRow, false);
            tiles.add(new Tile(metric, view));
            tileRow.addView(view);
        }
        pad(tileRow, columns);
        if (shown.isEmpty()) {
            note(getString(R.string.dashboard_none_supported));
        } else if (shown.size() < selected.size()) {
            List<String> names = new ArrayList<>();
            for (Metric metric : selected) {
                if (!shown.contains(metric)) {
                    names.add(metric.pid.name);
                }
            }
            note(getString(R.string.dashboard_missing, TextUtils.join(", ", names)));
        }
    }

    private LinearLayout row(int columns) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBaselineAligned(false);
        row.setWeightSum(columns);
        return row;
    }

    private void pad(LinearLayout row, int columns) {
        if (row == null) {
            return;
        }
        while (row.getChildCount() < columns) {
            LinearLayout.LayoutParams tile = (LinearLayout.LayoutParams) row.getChildAt(0).getLayoutParams();
            row.addView(new Space(this), new LinearLayout.LayoutParams(tile));
        }
    }

    private void note(String text) {
        View view = getLayoutInflater().inflate(R.layout.item_note, content, false);
        ((TextView) view.findViewById(R.id.note_text)).setText(text);
        view.findViewById(R.id.note_action).setOnClickListener(
                button -> startActivity(new Intent(this, ChooseDataActivity.class)));
        content.addView(view);
    }
}
