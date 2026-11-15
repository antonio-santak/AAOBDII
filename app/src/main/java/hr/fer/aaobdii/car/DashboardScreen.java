package hr.fer.aaobdii.car;

import android.Manifest;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.car.app.versioning.CarAppApiLevels;
import androidx.car.app.CarContext;
import androidx.car.app.CarToast;
import androidx.car.app.Screen;
import androidx.car.app.constraints.ConstraintManager;
import androidx.car.app.model.Action;
import androidx.car.app.model.ActionStrip;
import androidx.car.app.model.ItemList;
import androidx.car.app.model.ListTemplate;
import androidx.car.app.model.ParkedOnlyOnClickListener;
import androidx.car.app.model.Row;
import androidx.car.app.model.Template;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import hr.fer.aaobdii.ObdManager;
import hr.fer.aaobdii.ObdPreferences;
import hr.fer.aaobdii.R;
import hr.fer.aaobdii.obd.ObdResult;
import hr.fer.aaobdii.obd.Reading;

import java.util.Collections;

/**
 * Main car screen: live OBD values while connected, connection status otherwise.
 * Always a ListTemplate with the same title, so status changes and value updates are
 * template refreshes for the host rather than new screens (Android Auto limits those).
 */
public final class DashboardScreen extends Screen implements ObdManager.Listener {
    private static final int FALLBACK_ROW_LIMIT = 6;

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
                startLiveIfReady();
                invalidate();
            }

            @Override
            public void onStop(@NonNull LifecycleOwner owner) {
                obd.removeListener(DashboardScreen.this);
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
    @SuppressWarnings("deprecation") // setTitle/setHeaderAction/setActionStrip work on every Car API level.
    public Template onGetTemplate() {
        CarContext context = getCarContext();
        ListTemplate.Builder template = new ListTemplate.Builder()
                .setTitle(context.getString(R.string.car_title))
                .setHeaderAction(Action.APP_ICON);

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
                // Not polling anymore: don't show the last values as if they were current.
                ItemList rows = obd.isLive() ? liveList(live) : pausedList();
                template.setActionStrip(new ActionStrip.Builder()
                        .addAction(new Action.Builder()
                                .setTitle(context.getString(R.string.car_trouble_codes))
                                .setOnClickListener(() ->
                                        getScreenManager().push(new TroubleCodesScreen(context)))
                                .build())
                        .build());
                return template.setSingleList(rows).build();
            case NO_VEHICLE:
            case DISCONNECTED:
            default:
                return template.setSingleList(statusList(state)).build();
        }
    }

    private ItemList liveList(ObdResult live) {
        ItemList.Builder list = new ItemList.Builder();
        int limit = rowLimit();
        int count = 0;
        for (Reading reading : live.readings) {
            if (count++ >= limit) {
                break;
            }
            list.addItem(new Row.Builder()
                    .setTitle(reading.name)
                    .addText(reading.unit.isEmpty() ? reading.value : reading.value + " " + reading.unit)
                    .build());
        }
        if (count == 0) {
            list.setNoItemsMessage(getCarContext().getString(R.string.car_no_values));
        }
        return list.build();
    }

    /** Connected but not polling (stopped on the phone, or no selected PID is supported). */
    private ItemList pausedList() {
        CarContext context = getCarContext();
        return new ItemList.Builder()
                .addItem(new Row.Builder()
                        .setTitle(context.getString(R.string.car_live_stopped))
                        .addText(obd.getMessage())
                        .setOnClickListener(() -> {
                            liveRequested = false;
                            startLiveIfReady();
                        })
                        .build())
                .build();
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
        Row.Builder row = new Row.Builder()
                .setTitle(title)
                .addText(detail)
                .addText(context.getString(R.string.car_tap_to_connect));
        if (lastOutcome == CarConnector.Outcome.NO_PERMISSION) {
            // The permission dialog opens on the phone, so only allow it while parked.
            row.setOnClickListener(ParkedOnlyOnClickListener.create(this::requestBluetoothPermission));
        } else {
            row.setOnClickListener(this::connect);
        }
        return new ItemList.Builder().addItem(row.build()).build();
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

    private int rowLimit() {
        if (getCarContext().getCarAppApiLevel() < CarAppApiLevels.LEVEL_2) {
            return FALLBACK_ROW_LIMIT;
        }
        return getCarContext().getCarService(ConstraintManager.class)
                .getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST);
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
