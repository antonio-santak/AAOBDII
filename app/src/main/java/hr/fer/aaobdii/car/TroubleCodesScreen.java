package hr.fer.aaobdii.car;

import androidx.annotation.NonNull;
import androidx.car.app.CarContext;
import androidx.car.app.Screen;
import androidx.car.app.model.Action;
import androidx.car.app.model.ActionStrip;
import androidx.car.app.model.ItemList;
import androidx.car.app.model.ListTemplate;
import androidx.car.app.model.Row;
import androidx.car.app.model.Template;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import hr.fer.aaobdii.ObdManager;
import hr.fer.aaobdii.R;
import hr.fer.aaobdii.obd.ObdResult;
import hr.fer.aaobdii.obd.Pids;
import hr.fer.aaobdii.obd.Reading;

/**
 * Stored, pending and permanent trouble codes (OBD modes 03, 07, 0A) with descriptions.
 * Reading codes pauses live data; DashboardScreen restarts it when this screen is closed.
 */
public final class TroubleCodesScreen extends Screen implements ObdManager.Listener {
    private final ObdManager obd;
    private final CarRefresh refresh = new CarRefresh(this);
    private ObdResult before;
    private String messageBefore;
    private boolean waiting;

    public TroubleCodesScreen(@NonNull CarContext carContext) {
        super(carContext);
        obd = ObdManager.get(carContext);
        getLifecycle().addObserver(new DefaultLifecycleObserver() {
            @Override
            public void onCreate(@NonNull LifecycleOwner owner) {
                request();
            }

            @Override
            public void onStart(@NonNull LifecycleOwner owner) {
                obd.addListener(TroubleCodesScreen.this);
            }

            @Override
            public void onStop(@NonNull LifecycleOwner owner) {
                obd.removeListener(TroubleCodesScreen.this);
                refresh.cancel();
            }
        });
    }

    private void request() {
        before = obd.getTroubleResult();
        messageBefore = obd.getMessage();
        waiting = true;
        obd.requestTroubleCodes();
        invalidate();
    }

    @Override
    public void onObdUpdate() {
        refresh.request();
    }

    @NonNull
    @Override
    @SuppressWarnings("deprecation") // setTitle/setHeaderAction/setActionStrip work on every Car API level.
    public Template onGetTemplate() {
        CarContext context = getCarContext();
        ListTemplate.Builder template = new ListTemplate.Builder()
                .setTitle(context.getString(R.string.car_trouble_codes))
                .setHeaderAction(Action.BACK);

        ObdResult codes = obd.getTroubleResult();
        boolean arrived = codes != null && codes != before;
        if (arrived) {
            waiting = false;
        }
        boolean failed = waiting && obd.isError() && !obd.getMessage().equals(messageBefore);
        if (failed || obd.getState() != ObdManager.State.READY && !arrived) {
            waiting = false;
            return template.setSingleList(new ItemList.Builder()
                    .addItem(new Row.Builder()
                            .setTitle(context.getString(R.string.car_codes_failed))
                            .addText(obd.getMessage())
                            .build())
                    .build()).build();
        }
        if (waiting || codes == null) {
            return template.setLoading(true).build();
        }

        template.setActionStrip(new ActionStrip.Builder()
                .addAction(new Action.Builder()
                        .setTitle(context.getString(R.string.car_refresh))
                        .setOnClickListener(this::request)
                        .build())
                .build());

        ItemList.Builder list = new ItemList.Builder();
        boolean anyCode = false;
        for (Reading reading : codes.readings) {
            if (Pids.STATUS.equals(reading.group)) {
                // Mode 01 PID 01: "lampica kvara upaljena, pohranjenih kodova: 2"
                list.addItem(new Row.Builder()
                        .setTitle(context.getString(R.string.car_mil_status))
                        .addText(reading.value)
                        .build());
            } else {
                anyCode = true;
                list.addItem(new Row.Builder()
                        .setTitle(reading.name + "  ·  " + groupLabel(reading.group))
                        .addText(reading.value)
                        .build());
            }
        }
        if (!anyCode) {
            list.addItem(new Row.Builder()
                    .setTitle(context.getString(R.string.car_no_codes))
                    .build());
        }
        return template.setSingleList(list.build()).build();
    }

    private String groupLabel(String group) {
        switch (group) {
            case "Pohranjeni":
                return getCarContext().getString(R.string.car_code_stored);
            case "Na čekanju":
                return getCarContext().getString(R.string.car_code_pending);
            case "Trajni":
                return getCarContext().getString(R.string.car_code_permanent);
            default:
                return group;
        }
    }
}
