package hr.fer.aaobdii;

import android.content.Context;
import android.content.res.AssetManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;

import hr.fer.aaobdii.obd.AdapterInfo;
import hr.fer.aaobdii.obd.Dtc;
import hr.fer.aaobdii.obd.Elm327;
import hr.fer.aaobdii.obd.ElmResponse;
import hr.fer.aaobdii.obd.ObdResult;
import hr.fer.aaobdii.obd.Pid;
import hr.fer.aaobdii.obd.Pids;
import hr.fer.aaobdii.obd.Reading;
import hr.fer.aaobdii.obd.TrafficLog;
import hr.fer.aaobdii.transport.ObdTransport;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

public final class ObdManager {
    public enum State {
        DISCONNECTED, CONNECTING, INITIALIZING, DETECTING, NO_VEHICLE, READY
    }

    public interface Listener {
        void onObdUpdate();
    }

    private interface Task {
        void run(Elm327 elm) throws IOException;
    }

    public static final int CONNECT_TIMEOUT_MS = 15000;
    public static final long DEFAULT_INTERVAL_MS = 1000;
    public static final long MIN_INTERVAL_MS = 100;
    public static final long MAX_INTERVAL_MS = 60000;
    private static final int MAX_EXPORT_ROWS = 50000;
    private static final int LIVE_FAILURE_LIMIT = 3;
    private static final String DTC_FILE = "dtc_codes.properties";

    private static ObdManager instance;

    private final AssetManager assets;
    private final Handler worker;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<Listener> listeners = new ArrayList<>();
    private final TrafficLog traffic = new TrafficLog(400);
    private final ArrayDeque<String> exportRows = new ArrayDeque<>();
    private final SimpleDateFormat exportClock = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US);
    private final Dtc dtc = new Dtc();
    private final Runnable notifier = this::notifyListeners;
    private final Runnable liveTick = this::liveCycle;

    private volatile ObdTransport transport;
    private volatile Elm327 elm;
    private volatile State state = State.DISCONNECTED;
    private volatile String message = "nije spojeno";
    private volatile boolean error;
    private volatile String deviceName = "";
    private volatile AdapterInfo adapterInfo;
    private volatile String protocolName = "";
    private volatile Set<Integer> supported = Collections.emptySet();
    private volatile int protocol;
    private volatile boolean live;
    private volatile long liveInterval = DEFAULT_INTERVAL_MS;
    private volatile List<Integer> livePids = new ArrayList<>();
    private volatile int liveFailures;
    private volatile ObdResult result = new ObdResult("Rezultati", null, new ArrayList<Reading>());
    private volatile ObdResult liveResult;
    private volatile ObdResult troubleResult;
    private boolean dtcLoaded;

    private ObdManager(AssetManager assets) {
        this.assets = assets;
        HandlerThread thread = new HandlerThread("obd-worker");
        thread.start();
        worker = new Handler(thread.getLooper());
    }

    public static synchronized ObdManager get(Context context) {
        if (instance == null) {
            instance = new ObdManager(context.getApplicationContext().getAssets());
        }
        return instance;
    }

    public void addListener(Listener listener) {
        if (!listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    public State getState() {
        return state;
    }

    public String getMessage() {
        return message;
    }

    public boolean isError() {
        return error;
    }

    public String getDeviceName() {
        return deviceName;
    }

    public AdapterInfo getAdapterInfo() {
        return adapterInfo;
    }

    public String getProtocolName() {
        return protocolName;
    }

    public Set<Integer> getSupportedPids() {
        return supported;
    }

    public int getProtocol() {
        return protocol;
    }

    public boolean isLive() {
        return live;
    }

    public boolean isConnected() {
        return state == State.NO_VEHICLE || state == State.READY;
    }

    public ObdResult getResult() {
        return result;
    }

    /** Last live-data cycle; not replaced by other requests. Null until the first cycle after connecting. */
    public ObdResult getLiveResult() {
        return liveResult;
    }

    /** Last trouble-code read; not replaced by other requests. Null until codes are read. */
    public ObdResult getTroubleResult() {
        return troubleResult;
    }

    public long getLiveInterval() {
        return liveInterval;
    }

    public void connect(final ObdTransport newTransport) {
        shutdown();
        transport = newTransport;
        deviceName = newTransport.getName();
        update(State.CONNECTING, "otvaranje Bluetooth veze s uređajem " + deviceName + "\u2026", false);
        worker.post(() -> open(newTransport));
    }

    public void disconnect() {
        boolean active = state != State.DISCONNECTED;
        shutdown();
        if (active) {
            update(State.DISCONNECTED, "veza je prekinuta", false);
        }
    }

    public void setProtocol(final int newProtocol) {
        if (newProtocol == protocol) {
            return;
        }
        protocol = newProtocol;
        if (elm != null) {
            post("promjena protokola\u2026", e -> {
                e.selectProtocol(newProtocol);
                detect(e);
            });
        }
    }

    public void requestAdapterInfo() {
        post("čitanje podataka o adapteru\u2026", e -> {
            List<Reading> rows = new ArrayList<>();
            add(rows, "Adapter", "Bluetooth uređaj", deviceName);
            add(rows, "Adapter", "Identifikacija", e.info("ATI"));
            add(rows, "Adapter", "Opis", e.info("AT@1"));
            String chip = e.info("STI");
            if (!chip.isEmpty()) {
                add(rows, "Adapter", "STN čip", chip);
            }
            add(rows, "Adapter", "Napon akumulatora", e.info("ATRV"));
            add(rows, "Adapter", "Protokol", e.protocolName());
            add(rows, "Adapter", "Broj protokola", e.info("ATDPN"));
            publish("Podaci o adapteru", null, rows);
        });
    }

    public void requestVehicleInfo() {
        post("čitanje podataka o vozilu\u2026", e -> {
            if (!ensureVehicle(e)) {
                return;
            }
            List<Reading> rows = new ArrayList<>();
            add(rows, "Vozilo", "Protokol", protocolName);
            ElmResponse vin = e.request("0902", Elm327.REQUEST_TIMEOUT_MS);
            add(rows, "Vozilo", "VIN", orProblem(vin.ascii(0x49, 0x02, 0), vin));
            ElmResponse calibration = e.request("0904", Elm327.REQUEST_TIMEOUT_MS);
            add(rows, "Vozilo", "Kalibracijski ID", orProblem(calibration.ascii(0x49, 0x04, 16), calibration));
            ElmResponse ecu = e.request("090A", Elm327.REQUEST_TIMEOUT_MS);
            add(rows, "Vozilo", "Naziv ECU-a", orProblem(ecu.ascii(0x49, 0x0A, 0), ecu));
            for (int id : new int[] {0x1C, 0x51, 0xA6}) {
                if (supported.contains(id)) {
                    Reading reading = read(e, Pids.get(id), "Vozilo");
                    if (reading != null) {
                        rows.add(reading);
                    }
                }
            }
            publish("Podaci o vozilu", null, rows);
        });
    }

    public void requestSupportedPids() {
        post("čitanje podržanih PID-ova\u2026", e -> {
            if (!ensureVehicle(e)) {
                return;
            }
            List<Reading> rows = new ArrayList<>();
            for (Pid pid : Pids.all()) {
                if (supported.contains(pid.id)) {
                    rows.add(new Reading(pid.group, pid.command(), pid.label(), ""));
                }
            }
            for (int id : supported) {
                if (Pids.get(id) == null && id % 0x20 != 0) {
                    rows.add(new Reading("Aplikacija ne dekodira", String.format(Locale.US, "01%02X", id),
                            "vozilo podržava", ""));
                }
            }
            publish("Podržani PID-ovi", "vozilo prijavljuje " + supported.size(), rows);
        });
    }

    public void requestAllData() {
        post("čitanje svih podržanih vrijednosti\u2026", e -> {
            if (!ensureVehicle(e)) {
                return;
            }
            List<Reading> rows = new ArrayList<>();
            for (Pid pid : Pids.all()) {
                if (elm != e) {
                    return;
                }
                if (supported.contains(pid.id)) {
                    Reading reading = read(e, pid, pid.group);
                    if (reading != null) {
                        rows.add(reading);
                    }
                }
            }
            publish("Očitani podaci", "vrijednosti: " + rows.size(), rows);
        });
    }

    public void requestTroubleCodes() {
        post("čitanje kodova grešaka\u2026", e -> {
            if (!ensureVehicle(e)) {
                return;
            }
            loadDtcDescriptions();
            List<Reading> rows = new ArrayList<>();
            Reading status = read(e, Pids.get(0x01), Pids.STATUS);
            if (status != null) {
                rows.add(status);
            }
            int count = readCodes(e, "03", 0x43, "Pohranjeni", rows);
            count += readCodes(e, "07", 0x47, "Na čekanju", rows);
            count += readCodes(e, "0A", 0x4A, "Trajni", rows);
            troubleResult = new ObdResult("Kodovi grešaka", count == 0 ? "nema prijavljenih kodova grešaka" : "kodova: " + count, rows);
            publish(troubleResult.title, troubleResult.note, rows);
        });
    }

    public void requestRaw(String input) {
        final String command = input.replace(" ", "").toUpperCase(Locale.US);
        if (!isReadOnly(command)) {
            update(state, "\"" + command + "\" je blokiran: dopušteni su samo zahtjevi za čitanje "
                    + "(OBD načini 01, 02, 03, 05, 06, 07, 09, 0A te ATI, AT@1, AT@2, ATRV, ATDP, ATDPN, ATCS, STI, STDI)", true);
            return;
        }
        post("slanje " + command + "\u2026", e -> {
            boolean adapterCommand = command.startsWith("AT") || command.startsWith("ST");
            ElmResponse response = e.request(command,
                    adapterCommand ? Elm327.AT_TIMEOUT_MS : Elm327.SEARCH_TIMEOUT_MS);
            List<Reading> rows = new ArrayList<>();
            rows.add(new Reading("Zahtjev", "Naredba", command, ""));
            rows.add(new Reading("Zahtjev", "Stanje", response.summary(), ""));
            for (String line : response.lines) {
                rows.add(new Reading("Neobrađeni odgovor", "", line, ""));
            }
            decodeRaw(command, response, rows);
            publish("Zahtjev " + command, null, rows);
        });
    }

    public void startLive(List<Integer> pids, long intervalMs) {
        if (elm == null) {
            update(state, state == State.CONNECTING ? "spajanje je još u tijeku, pričekajte" : "najprije se spojite na adapter", true);
            return;
        }
        livePids = new ArrayList<>(pids);
        liveInterval = Math.max(MIN_INTERVAL_MS, Math.min(MAX_INTERVAL_MS, intervalMs));
        liveFailures = 0;
        live = true;
        worker.removeCallbacks(liveTick);
        worker.post(liveTick);
        update(state, "podaci uživo svakih " + liveInterval + " ms", false);
    }

    public void stopLive() {
        if (!live) {
            return;
        }
        live = false;
        worker.removeCallbacks(liveTick);
        update(state, "podaci uživo zaustavljeni", false);
    }

    public void showLog() {
        stopLive();
        List<Reading> rows = new ArrayList<>();
        for (String line : traffic.lines()) {
            rows.add(new Reading("Zapis komunikacije", "", line, ""));
        }
        result = new ObdResult("Zapis komunikacije", "redaka: " + rows.size(), rows);
        changed();
    }

    public String exportCsv() {
        synchronized (exportRows) {
            if (exportRows.isEmpty()) {
                return null;
            }
            StringBuilder csv = new StringBuilder("vrijeme,izvor,grupa,naziv,vrijednost,jedinica\n");
            for (String row : exportRows) {
                csv.append(row).append('\n');
            }
            return csv.toString();
        }
    }

    public int getExportRowCount() {
        synchronized (exportRows) {
            return exportRows.size();
        }
    }

    static boolean isReadOnly(String command) {
        return command.matches("ATI|AT@1|AT@2|ATRV|ATDP|ATDPN|ATCS|STI|STDI")
                || command.matches("(0[1235679]|0A)([0-9A-F]{2}){0,6}");
    }

    private void open(ObdTransport current) {
        try {
            current.connect(CONNECT_TIMEOUT_MS);
            if (transport != current) {
                return;
            }
            Elm327 e = new Elm327(current.getInputStream(), current.getOutputStream(), traffic);
            elm = e;
            update(State.INITIALIZING, "Bluetooth je spojen, prepoznavanje adaptera\u2026", false);
            AdapterInfo info = e.initialize(protocol);
            if (elm != e) {
                return;
            }
            adapterInfo = info;
            detect(e);
        } catch (IOException ex) {
            if (transport == current) {
                fail(elm == null
                        ? "spajanje na " + current.getName() + " nije uspjelo: " + ex.getMessage()
                        + ". Provjerite je li adapter priključen, ima li napajanje i ne koristi li ga drugi mobitel ili aplikacija."
                        : "greška adaptera: " + ex.getMessage());
            }
        } catch (RuntimeException ex) {
            if (transport == current) {
                fail("greška veze: " + ex);
            }
        }
    }

    private boolean detect(Elm327 e) throws IOException {
        update(State.DETECTING, "adapter je spreman, traženje vozila (kontakt mora biti uključen)\u2026", false);
        ElmResponse response = e.request("0100", Elm327.SEARCH_TIMEOUT_MS);
        if (elm != e) {
            return false;
        }
        if (response.payload(0x41, 0x00) == null) {
            protocolName = "";
            supported = Collections.emptySet();
            update(State.NO_VEHICLE, "vozilo ne odgovara: " + response.problem(), true);
            return false;
        }
        protocolName = e.protocolName();
        supported = readSupported(e, response);
        update(State.READY, "vozilo je spojeno, čitljivih vrijednosti: " + readableCount(), false);
        return true;
    }

    private boolean ensureVehicle(Elm327 e) throws IOException {
        return state == State.READY || detect(e);
    }

    private Set<Integer> readSupported(Elm327 e, ElmResponse first) throws IOException {
        Set<Integer> ids = new TreeSet<>();
        ElmResponse response = first;
        int base = 0;
        while (true) {
            long mask = 0;
            for (int[] frame : response.frames(0x41)) {
                if (frame.length >= 6 && frame[1] == base) {
                    mask |= ((long) frame[2] << 24) | (frame[3] << 16) | (frame[4] << 8) | frame[5];
                }
            }
            for (int bit = 0; bit < 32; bit++) {
                if ((mask & (1L << (31 - bit))) != 0) {
                    ids.add(base + bit + 1);
                }
            }
            if (base >= 0xE0 || !ids.contains(base + 0x20)) {
                break;
            }
            base += 0x20;
            response = e.request(String.format(Locale.US, "01%02X", base), Elm327.REQUEST_TIMEOUT_MS);
        }
        return Collections.unmodifiableSet(ids);
    }

    private int readableCount() {
        int count = 0;
        for (Pid pid : Pids.all()) {
            if (supported.contains(pid.id)) {
                count++;
            }
        }
        return count;
    }

    private void liveCycle() {
        Elm327 e = elm;
        if (!live || e == null) {
            return;
        }
        long start = SystemClock.elapsedRealtime();
        try {
            if (!ensureVehicle(e)) {
                live = false;
                changed();
                return;
            }
            List<Pid> pids = liveSelection();
            if (pids.isEmpty()) {
                live = false;
                update(state, "vozilo ne podržava nijednu odabranu vrijednost, odaberite druge u Prikazanim podacima", true);
                return;
            }
            List<Reading> rows = new ArrayList<>();
            for (Pid pid : pids) {
                if (!live || elm != e) {
                    return;
                }
                Reading reading = read(e, pid, pid.group);
                if (reading != null) {
                    rows.add(reading);
                }
            }
            if (rows.isEmpty()) {
                liveFailures++;
                if (liveFailures >= LIVE_FAILURE_LIMIT) {
                    live = false;
                    update(State.NO_VEHICLE, "podaci uživo zaustavljeni: vozilo je prestalo odgovarati", true);
                    return;
                }
            } else {
                liveFailures = 0;
                long took = SystemClock.elapsedRealtime() - start;
                liveResult = new ObdResult("Podaci uživo", "ažurirano " + clock() + ", ciklus " + took + " ms", rows);
                publish(liveResult.title, liveResult.note, rows);
            }
            if (live) {
                long took = SystemClock.elapsedRealtime() - start;
                worker.postDelayed(liveTick, Math.max(0, liveInterval - took));
            }
        } catch (IOException ex) {
            if (elm == e) {
                fail("veza je izgubljena: " + ex.getMessage());
            }
        } catch (RuntimeException ex) {
            if (elm == e) {
                live = false;
                update(state, "neočekivan odgovor: " + ex, true);
            }
        }
    }

    private List<Pid> liveSelection() {
        List<Pid> pids = new ArrayList<>();
        for (int id : livePids) {
            Pid pid = Pids.get(id);
            if (pid != null && supported.contains(id)) {
                pids.add(pid);
            }
        }
        return pids;
    }

    private Reading read(Elm327 e, Pid pid, String group) throws IOException {
        ElmResponse response = e.request(pid.command(), Elm327.REQUEST_TIMEOUT_MS);
        int[] data = response.payload(0x41, pid.id);
        if (data == null || data.length < pid.bytes) {
            return null;
        }
        return new Reading(group, pid.name, pid.format(data), pid.unit);
    }

    private int readCodes(Elm327 e, String command, int service, String group, List<Reading> rows) throws IOException {
        ElmResponse response = e.request(command, Elm327.REQUEST_TIMEOUT_MS);
        List<String> codes = Dtc.parse(response, service);
        for (String code : codes) {
            rows.add(new Reading(group, code, dtc.describe(code), ""));
        }
        return codes.size();
    }

    private void decodeRaw(String command, ElmResponse response, List<Reading> rows) {
        if (command.length() == 4 && command.startsWith("01")) {
            Pid pid = Pids.get(Integer.parseInt(command.substring(2), 16));
            int[] data = pid == null ? null : response.payload(0x41, pid.id);
            if (data != null && data.length >= pid.bytes) {
                rows.add(new Reading("Dekodirano", pid.name, pid.format(data), pid.unit));
            }
        } else if (command.length() == 4 && command.startsWith("09")) {
            String text = response.ascii(0x49, Integer.parseInt(command.substring(2), 16), 0);
            if (!text.isEmpty()) {
                rows.add(new Reading("Dekodirano", "Tekst", text, ""));
            }
        } else if (command.equals("03") || command.equals("07") || command.equals("0A")) {
            loadDtcDescriptions();
            int service = Integer.parseInt(command, 16) + 0x40;
            for (String code : Dtc.parse(response, service)) {
                rows.add(new Reading("Dekodirano", code, dtc.describe(code), ""));
            }
        }
    }

    private void loadDtcDescriptions() {
        if (dtcLoaded) {
            return;
        }
        dtcLoaded = true;
        InputStream in = null;
        try {
            in = assets.open(DTC_FILE);
            dtc.load(in);
        } catch (IOException ex) {
            traffic.add("# opisi kodova grešaka nisu dostupni: " + ex.getMessage());
        } finally {
            closeQuietly(in);
        }
    }

    private void post(final String busy, final Task task) {
        final Elm327 current = elm;
        if (current == null) {
            update(state, state == State.CONNECTING ? "spajanje je još u tijeku, pričekajte" : "najprije se spojite na adapter", true);
            return;
        }
        stopLive();
        worker.post(() -> {
            if (elm != current) {
                return;
            }
            update(state, busy, false);
            try {
                task.run(current);
            } catch (IOException ex) {
                if (elm == current) {
                    fail("veza je izgubljena: " + ex.getMessage());
                }
            } catch (RuntimeException ex) {
                if (elm == current) {
                    update(state, "neočekivan odgovor: " + ex, true);
                }
            }
        });
    }

    private void publish(String title, String note, List<Reading> rows) {
        record(title, rows);
        result = new ObdResult(title, note, rows);
        if (live) {
            changed();
        } else {
            update(state, title + ": primljeno", false);
        }
    }

    private void record(String source, List<Reading> rows) {
        synchronized (exportRows) {
            for (Reading row : rows) {
                exportRows.addLast(csv(exportClock.format(new Date(row.time))) + "," + csv(source) + ","
                        + csv(row.group) + "," + csv(row.name) + "," + csv(row.value) + "," + csv(row.unit));
            }
            while (exportRows.size() > MAX_EXPORT_ROWS) {
                exportRows.removeFirst();
            }
        }
    }

    private void fail(String text) {
        shutdown();
        update(State.DISCONNECTED, text, true);
    }

    private void shutdown() {
        live = false;
        worker.removeCallbacksAndMessages(null);
        Elm327 oldElm = elm;
        elm = null;
        if (oldElm != null) {
            oldElm.close();
        }
        ObdTransport oldTransport = transport;
        transport = null;
        if (oldTransport != null) {
            oldTransport.close();
        }
        adapterInfo = null;
        protocolName = "";
        supported = Collections.emptySet();
        liveResult = null;
        troubleResult = null;
    }

    private void update(State newState, String text, boolean isError) {
        state = newState;
        message = text;
        error = isError;
        traffic.add("# " + text);
        changed();
    }

    private void changed() {
        main.post(notifier);
    }

    private void notifyListeners() {
        for (Listener listener : new ArrayList<>(listeners)) {
            listener.onObdUpdate();
        }
    }

    private static void add(List<Reading> rows, String group, String name, String value) {
        rows.add(new Reading(group, name, value.isEmpty() ? "nije prijavljeno" : value, ""));
    }

    private static String orProblem(String value, ElmResponse response) {
        return value.isEmpty() ? "nije dostupno (" + response.problem() + ")" : value;
    }

    private static String clock() {
        return new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
    }

    private static String csv(String value) {
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    private static void closeQuietly(Closeable closeable) {
        if (closeable == null) {
            return;
        }
        try {
            closeable.close();
        } catch (IOException ignored) {
        }
    }
}
