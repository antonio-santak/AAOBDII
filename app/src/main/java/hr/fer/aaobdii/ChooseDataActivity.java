package hr.fer.aaobdii;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.CheckedTextView;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import hr.fer.aaobdii.ui.Metric;
import hr.fer.aaobdii.ui.Metrics;
import hr.fer.aaobdii.ui.Views;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class ChooseDataActivity extends Activity {
    public static final String EXTRA_FIRST_RUN = "first_run";
    private static final String STATE_SELECTED = "selected";

    private final Set<Integer> selected = new HashSet<>();
    private final Set<Integer> saved = new HashSet<>();
    private final List<Choice> choices = new ArrayList<>();
    private final Map<Metric.Group, View> headers = new EnumMap<>(Metric.Group.class);
    private boolean firstRun;
    private TextView countView;
    private TextView emptyView;
    private Button doneButton;
    private int normalColor;
    private int errorColor;
    private Object backCallback;

    private static final class Choice {
        final Metric metric;
        final CheckedTextView view;
        final String search;

        Choice(Metric metric, CheckedTextView view, String search) {
            this.metric = metric;
            this.view = view;
            this.search = search;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_choose_data);
        setActionBar(findViewById(R.id.toolbar));
        firstRun = getIntent().getBooleanExtra(EXTRA_FIRST_RUN, false);
        countView = findViewById(R.id.count);
        emptyView = findViewById(R.id.empty);
        doneButton = findViewById(R.id.done);
        normalColor = countView.getCurrentTextColor();
        errorColor = getColor(R.color.error);
        if (firstRun) {
            setTitle(R.string.choose_title);
            findViewById(R.id.intro).setVisibility(View.VISIBLE);
            doneButton.setText(R.string.choose_continue);
        } else {
            getActionBar().setDisplayHomeAsUpEnabled(true);
            doneButton.setText(R.string.choose_save);
        }
        doneButton.setOnClickListener(view -> save());
        Views.applyWindowInsets(findViewById(R.id.root));
        for (Metric metric : Metrics.of(ObdPreferences.livePids(this))) {
            saved.add(metric.pid.id);
        }
        int[] restored = savedInstanceState == null ? null : savedInstanceState.getIntArray(STATE_SELECTED);
        if (restored == null) {
            selected.addAll(saved);
        } else {
            for (int id : restored) {
                selected.add(id);
            }
        }
        buildList();
        EditText search = findViewById(R.id.search);
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable text) {
                filter(text.toString());
            }
        });
        search.setOnEditorActionListener((view, actionId, event) -> {
            if (actionId != EditorInfo.IME_ACTION_SEARCH) {
                return false;
            }
            getSystemService(InputMethodManager.class).hideSoftInputFromWindow(view.getWindowToken(), 0);
            return true;
        });
        update();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        int[] ids = new int[selected.size()];
        int i = 0;
        for (int id : selected) {
            ids[i++] = id;
        }
        outState.putIntArray(STATE_SELECTED, ids);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.choose_data, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == android.R.id.home) {
            leave();
        } else if (id == R.id.menu_recommended) {
            selected.clear();
            selected.addAll(Metrics.recommended());
            update();
        } else if (id == R.id.menu_clear) {
            selected.clear();
            update();
        } else {
            return super.onOptionsItemSelected(item);
        }
        return true;
    }

    @Override
    @SuppressLint("GestureBackNavigation")
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        leave();
    }

    private void buildList() {
        LinearLayout list = findViewById(R.id.list);
        LayoutInflater inflater = getLayoutInflater();
        Set<Integer> supported = ObdManager.get(this).getSupportedPids();
        int secondary = Views.color(this, android.R.attr.textColorSecondary);
        Metric.Group group = null;
        for (Metric metric : Metrics.all()) {
            if (metric.group != group) {
                group = metric.group;
                TextView header = (TextView) inflater.inflate(R.layout.item_header, list, false);
                header.setText(group.title);
                list.addView(header);
                headers.put(group, header);
            }
            boolean unsupported = !supported.isEmpty() && !supported.contains(metric.pid.id);
            String detail = describe(metric, unsupported);
            SpannableStringBuilder text = new SpannableStringBuilder(metric.pid.name);
            if (!detail.isEmpty()) {
                int start = text.length();
                text.append('\n').append(detail);
                text.setSpan(new RelativeSizeSpan(0.82f), start, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                text.setSpan(new ForegroundColorSpan(secondary), start, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            CheckedTextView view = (CheckedTextView) inflater.inflate(R.layout.item_choice, list, false);
            view.setText(text);
            String search = (metric.pid.name + " " + getString(group.title) + " " + metric.pid.unit).toLowerCase(Locale.US);
            final Choice choice = new Choice(metric, view, search);
            view.setOnClickListener(clicked -> toggle(choice));
            list.addView(view);
            choices.add(choice);
        }
    }

    private String describe(Metric metric, boolean unsupported) {
        if (unsupported) {
            return getString(R.string.choice_unsupported);
        }
        String unit = metric.pid.unit;
        switch (metric.style) {
            case DIAL:
                return getString(R.string.choice_dial, unit);
            case ARC:
            case BAR:
                return getString(R.string.choice_bar, unit);
            default:
                return unit;
        }
    }

    private void toggle(Choice choice) {
        int id = choice.metric.pid.id;
        if (selected.contains(id)) {
            selected.remove(id);
        } else if (selected.size() >= Metrics.MAX_SELECTED) {
            Toast.makeText(this, getString(R.string.choose_limit, Metrics.MAX_SELECTED), Toast.LENGTH_SHORT).show();
            return;
        } else {
            selected.add(id);
        }
        update();
    }

    private void update() {
        for (Choice choice : choices) {
            choice.view.setChecked(selected.contains(choice.metric.pid.id));
        }
        int count = selected.size();
        if (count == 0) {
            countView.setText(R.string.choose_none);
        } else if (count > Metrics.MAX_SELECTED) {
            countView.setText(getString(R.string.choose_too_many, count, Metrics.MAX_SELECTED));
        } else {
            countView.setText(getString(R.string.choose_count, count, Metrics.MAX_SELECTED));
        }
        countView.setTextColor(canSave() ? normalColor : errorColor);
        doneButton.setEnabled(canSave());
        updateBackCallback();
    }

    private void filter(String query) {
        String text = query.trim().toLowerCase(Locale.US);
        Set<Metric.Group> visible = EnumSet.noneOf(Metric.Group.class);
        for (Choice choice : choices) {
            boolean show = text.isEmpty() || choice.search.contains(text);
            choice.view.setVisibility(show ? View.VISIBLE : View.GONE);
            if (show) {
                visible.add(choice.metric.group);
            }
        }
        for (Map.Entry<Metric.Group, View> header : headers.entrySet()) {
            header.getValue().setVisibility(visible.contains(header.getKey()) ? View.VISIBLE : View.GONE);
        }
        emptyView.setText(getString(R.string.choose_no_match, query.trim()));
        emptyView.setVisibility(visible.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private boolean canSave() {
        return !selected.isEmpty() && selected.size() <= Metrics.MAX_SELECTED;
    }

    private boolean isDirty() {
        return !selected.equals(saved);
    }

    private void save() {
        if (!canSave()) {
            return;
        }
        List<Integer> ids = new ArrayList<>();
        for (Metric metric : Metrics.of(selected)) {
            ids.add(metric.pid.id);
        }
        ObdPreferences.saveLivePids(this, ids);
        ObdManager obd = ObdManager.get(this);
        if (obd.isLive()) {
            obd.startLive(ids, ObdPreferences.liveInterval(this));
        }
        if (firstRun) {
            startActivity(new Intent(this, MainActivity.class));
        }
        finish();
    }

    private void leave() {
        if (firstRun || !isDirty()) {
            finish();
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(R.string.choose_unsaved)
                .setNegativeButton(R.string.choose_discard, (dialog, which) -> finish())
                .setNeutralButton(R.string.cancel, null);
        if (canSave()) {
            builder.setPositiveButton(R.string.choose_save, (dialog, which) -> save());
        }
        builder.show();
    }

    private void updateBackCallback() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return;
        }
        boolean intercept = !firstRun && isDirty();
        if (intercept && backCallback == null) {
            OnBackInvokedCallback callback = this::leave;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback);
            backCallback = callback;
        } else if (!intercept && backCallback != null) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback((OnBackInvokedCallback) backCallback);
            backCallback = null;
        }
    }
}
