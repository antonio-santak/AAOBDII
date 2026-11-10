package hr.fer.aaobdii.obd;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;

public final class Elm327 {
    public static final long AT_TIMEOUT_MS = 3000;
    public static final long RESET_TIMEOUT_MS = 5000;
    public static final long REQUEST_TIMEOUT_MS = 5000;
    public static final long SEARCH_TIMEOUT_MS = 30000;
    private static final long RESYNC_TIMEOUT_MS = 1000;
    private static final long POLL_MS = 5;

    private final InputStream in;
    private final OutputStream out;
    private final TrafficLog log;
    private volatile boolean closed;

    public Elm327(InputStream in, OutputStream out, TrafficLog log) {
        this.in = in;
        this.out = out;
        this.log = log;
    }

    public void close() {
        closed = true;
    }

    public synchronized ElmResponse request(String command, long timeoutMs) throws IOException {
        discardInput();
        log.add("> " + command);
        out.write((command + "\r").getBytes("US-ASCII"));
        out.flush();
        String raw = readUntilPrompt(timeoutMs);
        if (raw == null) {
            log.add("< no answer within " + timeoutMs + " ms");
            out.write(' ');
            out.flush();
            readUntilPrompt(RESYNC_TIMEOUT_MS);
            return ElmResponse.timeout(command);
        }
        ElmResponse response = ElmResponse.parse(command, raw);
        for (String line : response.lines) {
            log.add("< " + line);
        }
        return response;
    }

    public AdapterInfo initialize(int protocol) throws IOException {
        String identity = request("ATZ", RESET_TIMEOUT_MS).text();
        if (!isElm(identity)) {
            identity = request("ATI", AT_TIMEOUT_MS).text();
        }
        boolean answers = request("ATE0", AT_TIMEOUT_MS).isOk();
        if (!answers && !isElm(identity)) {
            throw new IOException("the device does not answer like an ELM327 OBD-II adapter");
        }
        request("ATL0", AT_TIMEOUT_MS);
        request("ATS0", AT_TIMEOUT_MS);
        request("ATH0", AT_TIMEOUT_MS);
        request("ATAT1", AT_TIMEOUT_MS);
        selectProtocol(protocol);
        String version = info("ATI");
        return new AdapterInfo(version.isEmpty() ? identity : version, info("AT@1"), info("ATRV"), info("STI"));
    }

    public String info(String command) throws IOException {
        ElmResponse response = request(command, AT_TIMEOUT_MS);
        return response.hasData() ? response.text() : "";
    }

    public boolean selectProtocol(int protocol) throws IOException {
        return request("ATSP" + Integer.toHexString(protocol).toUpperCase(Locale.US), AT_TIMEOUT_MS).isOk();
    }

    public String protocolName() throws IOException {
        String name = info("ATDP");
        if (name.toUpperCase(Locale.US).startsWith("AUTO,")) {
            name = name.substring(5).trim();
        }
        return name;
    }

    public static boolean isElm(String text) {
        String upper = text.toUpperCase(Locale.US);
        return upper.contains("ELM") || upper.contains("STN") || upper.contains("OBD");
    }

    private void discardInput() throws IOException {
        byte[] buffer = new byte[256];
        int available = in.available();
        while (available > 0) {
            if (in.read(buffer, 0, Math.min(buffer.length, available)) < 0) {
                throw new IOException("the adapter closed the connection");
            }
            available = in.available();
        }
    }

    private String readUntilPrompt(long timeoutMs) throws IOException {
        StringBuilder text = new StringBuilder();
        byte[] buffer = new byte[256];
        long deadline = System.nanoTime() + timeoutMs * 1000000L;
        while (!closed) {
            int available = in.available();
            if (available > 0) {
                int count = in.read(buffer, 0, Math.min(buffer.length, available));
                if (count < 0) {
                    throw new IOException("the adapter closed the connection");
                }
                for (int i = 0; i < count; i++) {
                    char c = (char) (buffer[i] & 0xFF);
                    if (c == '>') {
                        return text.toString();
                    }
                    if (c >= ' ' || c == '\r' || c == '\n') {
                        text.append(c);
                    }
                }
            } else if (System.nanoTime() - deadline > 0) {
                return null;
            } else {
                pause();
            }
        }
        throw new IOException("connection closed");
    }

    private static void pause() throws IOException {
        try {
            Thread.sleep(POLL_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted");
        }
    }
}
