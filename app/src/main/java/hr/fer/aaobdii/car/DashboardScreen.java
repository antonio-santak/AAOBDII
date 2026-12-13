package hr.fer.aaobdii.car;

import android.Manifest;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.annotation.OptIn;
import androidx.car.app.versioning.CarAppApiLevels;
import androidx.car.app.CarContext;
import androidx.car.app.CarToast;
import androidx.car.app.Screen;
import androidx.car.app.annotations.ExperimentalCarApi;
import androidx.car.app.constraints.ConstraintManager;
import androidx.car.app.model.Action;
import androidx.car.app.model.GridItem;
import androidx.car.app.model.GridTemplate;
import androidx.car.app.model.ItemList;
import androidx.car.app.model.OnClickListener;
import androidx.car.app.model.ParkedOnlyOnClickListener;
import androidx.car.app.model.Template;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import hr.fer.aaobdii.LiveScreens;
import hr.fer.aaobdii.ObdManager;
import hr.fer.aaobdii.ObdPreferences;
import hr.fer.aaobdii.R;
import hr.fer.aaobdii.obd.ObdResult;
import hr.fer.aaobdii.obd.Reading;
import hr.fer.aaobdii.ui.Metric;
import hr.fer.aaobdii.ui.Metrics;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Main car screen: live OBD values while connected, connection status otherwise.
 * Always a GridTemplate with the same title, so status changes and value updates are
 * template refreshes for the host rather than new screens (Android Auto limits those).
 */
public final class DashboardScreen extends Screen implements ObdManager.Listener {
    private static final int FALLBACK_ITEM_LIMIT = 6;

    private final ObdManager obd;
    private final CarRefresh refresh = new CarRefresh(this);
    private boolean liveRequested;
    private CarConnector.Outcome lastOutcome;

    public DashboardScreen(@NonNull CarContext carContext) {
        super(carContext);
        obd = ObdManager.get(carContext);
        getLifecycle().addObserver(new DefaultLifecycleObserver() {
            @Override
            public void onCreate(@NonNull LifecycleOwner owner) {
                // Connect to the adapter chosen on the phone as soon as the car screen opens.
                lastOutcome = CarConnector.connectSaved(getCarContext());
            }

            @Override
            public void onStart(@NonNull LifecycleOwner owner) {
                // Also runs when coming back from the trouble-code screen, which stopped live data.
                liveRequested = false;
                obd.addListener(DashboardScreen.this);
                LiveScreens.shown(DashboardScreen.this);
                startLiveIfReady();
                invalidate();
            }

            @Override
            public void onStop(@NonNull LifecycleOwner owner) {
                obd.removeListener(DashboardScreen.this);
                LiveScreens.hidden(getCarContext(), DashboardScreen.this);
                refresh.cancel();
            }
        });
    }

    @Override
    public void onObdUpdate() {
        startLiveIfReady();
        refresh.request();
    }

    private void startLiveIfReady() {
        if (obd.getState() != ObdManager.State.READY) {
            liveRequested = false;
            return;
        }
        // One automatic start per connection, so a phone-side "Stop live" or an
        // unsupported PID selection does not turn into an endless restart loop.
        if (!obd.isLive() && !liveRequested) {
            liveRequested = true;
            obd.startLive(ObdPreferences.livePids(getCarContext()), ObdPreferences.liveInterval(getCarContext()));
        }
    }

    @NonNull
    @Override
    @OptIn(markerClass = ExperimentalCarApi.class)
    @SuppressWarnings("deprecation") // setTitle/setHeaderAction work on every Car API level.
    public Template onGetTemplate() {
        CarContext context = getCarContext();
        GridTemplate.Builder template = new GridTemplate.Builder()
                .setTitle(context.getString(R.string.car_title))
                .setHeaderAction(Action.APP_ICON)
                .setItemSize(GridTemplate.ITEM_SIZE_LARGE);

        ObdManager.State state = obd.getState();
        switch (state) {
            case CONNECTING:
            case INITIALIZING:
            case DETECTING:
                return template.setLoading(true).build();
            case READY:
                ObdResult live = obd.getLiveResult();
                if (obd.isLive() && live == null) {
                    return template.setLoading(true).build();
                }
                return template.setSingleList(readyList(live)).build();
            case NO_VEHICLE:
            case DISCONNECTED:
            default:
                return template.setSingleList(statusList(state)).build();
        }
    }

    private ItemList readyList(ObdResult live) {
        CarContext context = getCarContext();
        CardPainter cards = new CardPainter(context, context.isDarkMode());
        ItemList.Builder list = new ItemList.Builder();
        if (obd.isLive()) {
            List<Metric> metrics = Metrics.available(Metrics.of(ObdPreferences.livePids(context)),
                    obd.getSupportedPids());
            Map<String, Reading> readings = Metrics.readings(live);
            int limit = Math.min(metrics.size(), Math.max(1, gridLimit() - 1));
            for (Metric metric : metrics.subList(0, limit)) {
                list.addItem(new GridItem.Builder()
                        .setTitle(metric.pid.name)
                        .setImage(cards.metric(metric, readings.get(metric.pid.name)), GridItem.IMAGE_TYPE_LARGE)
                        .build());
            }
            if (metrics.isEmpty()) {
                list.addItem(item(cards, R.drawable.glyph_warning, context.getString(R.string.car_no_values),
                        null, null));
            }
        } else {
            // Not polling anymore: don't show the last values as if they were current.
            list.addItem(pausedItem(cards));
        }
        list.addItem(item(cards, R.drawable.glyph_build, context.getString(R.string.car_trouble_codes), null,
                () -> getScreenManager().push(new TroubleCodesScreen(context))));
        return list.build();
    }

    /** Connected but not polling (stopped on the phone, or no selected PID is supported). */
    private GridItem pausedItem(CardPainter cards) {
        return item(cards, R.drawable.glyph_play, getCarContext().getString(R.string.car_live_stopped),
                obd.getMessage(), () -> {
                    liveRequested = false;
                    startLiveIfReady();
                });
    }

    private ItemList statusList(ObdManager.State state) {
        CarContext context = getCarContext();
        String title;
        String detail;
        if (state == ObdManager.State.NO_VEHICLE) {
            title = context.getString(R.string.car_no_vehicle);
            detail = context.getString(R.string.car_no_vehicle_hint);
        } else if (lastOutcome != null && lastOutcome != CarConnector.Outcome.STARTED
                && lastOutcome != CarConnector.Outcome.ALREADY_CONNECTED) {
            title = context.getString(R.string.car_not_connected);
            detail = context.getString(outcomeText(lastOutcome));
        } else {
            title = context.getString(R.string.car_not_connected);
            detail = obd.getMessage();
        }
        OnClickListener listener;
        if (lastOutcome == CarConnector.Outcome.NO_PERMISSION) {
            // The permission dialog opens on the phone, so only allow it while parked.
            listener = ParkedOnlyOnClickListener.create(this::requestBluetoothPermission);
        } else {
            listener = this::connect;
        }
        int glyph = state == ObdManager.State.NO_VEHICLE ? R.drawable.glyph_car : R.drawable.glyph_bluetooth;
        CardPainter cards = new CardPainter(context, context.isDarkMode());
        return new ItemList.Builder().addItem(item(cards, glyph, title, detail, listener)).build();
    }

    private GridItem item(CardPainter cards, int glyph, String title, String text, OnClickListener listener) {
        GridItem.Builder item = new GridItem.Builder()
                .setTitle(title)
                .setImage(cards.glyph(glyph), GridItem.IMAGE_TYPE_LARGE);
        if (text != null && !text.isEmpty()) {
            item.setText(text);
        }
        if (listener != null) {
            item.setOnClickListener(listener);
        }
        return item.build();
    }

    private void connect() {
        if (obd.getState() == ObdManager.State.NO_VEHICLE) {
            obd.disconnect();
        }
        lastOutcome = CarConnector.connectSaved(getCarContext());
        invalidate();
    }

    private void requestBluetoothPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            connect();
            return;
        }
        getCarContext().requestPermissions(
                Collections.singletonList(Manifest.permission.BLUETOOTH_CONNECT),
                (granted, rejected) -> {
                    if (granted.contains(Manifest.permission.BLUETOOTH_CONNECT)) {
                        connect();
                    } else {
                        CarToast.makeText(getCarContext(), R.string.car_permission_denied, CarToast.LENGTH_LONG).show();
                    }
                });
    }

    private int gridLimit() {
        if (getCarContext().getCarAppApiLevel() < CarAppApiLevels.LEVEL_2) {
            return FALLBACK_ITEM_LIMIT;
        }
        return getCarContext().getCarService(ConstraintManager.class)
                .getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_GRID);
    }

    static int outcomeText(CarConnector.Outcome outcome) {
        switch (outcome) {
            case NO_PERMISSION:
                return R.string.car_need_permission;
            case NO_BLUETOOTH:
                return R.string.car_no_bluetooth;
            case BLUETOOTH_OFF:
                return R.string.car_bluetooth_off;
            case NO_ADAPTER:
                return R.string.car_no_adapter;
            default:
                return R.string.car_tap_to_connect;
        }
    }
}
