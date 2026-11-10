package hr.fer.aaobdii.obd;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public final class ElmResponse {
    public enum Status {
        OK("OK"),
        DATA("data received"),
        NO_DATA("NO DATA: the vehicle did not answer, the request is probably not supported"),
        UNKNOWN_COMMAND("?: the adapter did not understand the request"),
        UNABLE_TO_CONNECT("UNABLE TO CONNECT: no vehicle found, check that the ignition is on"),
        BUS_INIT_ERROR("BUS INIT ERROR: the vehicle bus did not start, check the ignition or choose another protocol"),
        BUS_BUSY("BUS BUSY: too much traffic on the vehicle bus"),
        BUS_ERROR("BUS ERROR: bus fault, check the connector or choose another protocol"),
        CAN_ERROR("CAN ERROR: wrong CAN speed or bus fault, choose another protocol"),
        DATA_ERROR("DATA ERROR: the answer from the vehicle was corrupted"),
        BUFFER_FULL("BUFFER FULL: the adapter could not keep up"),
        STOPPED("STOPPED: the request was interrupted"),
        ERROR("ERROR: the adapter reported an internal error"),
        TIMEOUT("TIMEOUT: the adapter did not answer in time");

        public final String text;

        Status(String text) {
            this.text = text;
        }
    }

    private static final Pattern LENGTH_LINE = Pattern.compile("[0-9A-F]{3}");
    private static final Pattern FRAME_LINE = Pattern.compile("[0-9A-F]:[0-9A-F]*");
    private static final Pattern HEX_LINE = Pattern.compile("([0-9A-F]{2})+");

    public final String command;
    public final Status status;
    public final List<String> lines;
    public final List<String> messages;

    private ElmResponse(String command, Status status, List<String> lines, List<String> messages) {
        this.command = command;
        this.status = status;
        this.lines = Collections.unmodifiableList(lines);
        this.messages = Collections.unmodifiableList(messages);
    }

    public static ElmResponse timeout(String command) {
        return new ElmResponse(command, Status.TIMEOUT, new ArrayList<String>(), new ArrayList<String>());
    }

    public static ElmResponse parse(String command, String raw) {
        String echo = clean(command);
        List<String> lines = new ArrayList<>();
        for (String part : raw.split("[\\r\\n]+")) {
            String line = part.trim();
            if (!line.isEmpty() && !line.startsWith("+") && !clean(line).equals(echo)) {
                lines.add(line);
            }
        }
        Status error = null;
        boolean ok = false;
        boolean text = false;
        for (String line : lines) {
            String cleaned = clean(line);
            if (isProgress(cleaned)) {
                continue;
            }
            Status status = statusOf(cleaned);
            if (status == Status.OK) {
                ok = true;
            } else if (status == null) {
                text = true;
            } else if (error == null) {
                error = status;
            }
        }
        List<String> messages = hexMessages(lines);
        Status status;
        if (error != null && (error != Status.NO_DATA || messages.isEmpty())) {
            status = error;
        } else if (text) {
            status = Status.DATA;
        } else if (ok) {
            status = Status.OK;
        } else {
            status = Status.NO_DATA;
        }
        return new ElmResponse(command, status, lines, messages);
    }

    public boolean isOk() {
        return status == Status.OK;
    }

    public boolean hasData() {
        return status == Status.DATA;
    }

    public String text() {
        StringBuilder text = new StringBuilder();
        for (String line : lines) {
            String cleaned = clean(line);
            if (isProgress(cleaned) || statusOf(cleaned) != null) {
                continue;
            }
            if (text.length() > 0) {
                text.append(' ');
            }
            text.append(line);
        }
        return text.toString();
    }

    public List<int[]> frames(int service) {
        List<int[]> frames = new ArrayList<>();
        for (String message : messages) {
            int[] data = bytes(message);
            if (data.length > 0 && data[0] == service) {
                frames.add(data);
            }
        }
        return frames;
    }

    public int[] payload(int service, int pid) {
        for (int[] data : frames(service)) {
            if (data.length >= 2 && data[1] == pid) {
                return Arrays.copyOfRange(data, 2, data.length);
            }
        }
        return null;
    }

    public String ascii(int service, int pid, int chunk) {
        StringBuilder result = new StringBuilder();
        StringBuilder part = new StringBuilder();
        int count = 0;
        for (int[] data : frames(service)) {
            if (data.length < 3 || data[1] != pid) {
                continue;
            }
            for (int i = 3; i < data.length; i++) {
                if (data[i] >= 0x20 && data[i] < 0x7F) {
                    part.append((char) data[i]);
                }
                count++;
                if (chunk > 0 && count % chunk == 0) {
                    appendPart(result, part);
                }
            }
        }
        appendPart(result, part);
        return result.toString();
    }

    public String negativeResponse() {
        for (int[] data : frames(0x7F)) {
            if (data.length >= 3) {
                return describeNegative(data[2]);
            }
        }
        return null;
    }

    public String summary() {
        String negative = negativeResponse();
        return negative != null ? negative : status.text;
    }

    public String problem() {
        String negative = negativeResponse();
        if (negative != null) {
            return negative;
        }
        return status == Status.DATA ? "unexpected answer \"" + text() + "\"" : status.text;
    }

    static int[] bytes(String hex) {
        int[] data = new int[hex.length() / 2];
        for (int i = 0; i < data.length; i++) {
            data[i] = Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        }
        return data;
    }

    static String clean(String text) {
        return text.replace(" ", "").toUpperCase(Locale.US);
    }

    private static boolean isProgress(String cleaned) {
        return cleaned.startsWith("SEARCHING") || (cleaned.startsWith("BUSINIT") && !cleaned.contains("ERR"));
    }

    private static Status statusOf(String cleaned) {
        if (cleaned.equals("OK")) {
            return Status.OK;
        }
        if (cleaned.equals("?")) {
            return Status.UNKNOWN_COMMAND;
        }
        if (cleaned.startsWith("NODATA")) {
            return Status.NO_DATA;
        }
        if (cleaned.contains("UNABLETOCONNECT")) {
            return Status.UNABLE_TO_CONNECT;
        }
        if (cleaned.startsWith("BUSINIT")) {
            return Status.BUS_INIT_ERROR;
        }
        if (cleaned.startsWith("BUSBUSY")) {
            return Status.BUS_BUSY;
        }
        if (cleaned.startsWith("BUSERROR") || cleaned.startsWith("FBERROR")) {
            return Status.BUS_ERROR;
        }
        if (cleaned.startsWith("CANERROR")) {
            return Status.CAN_ERROR;
        }
        if (cleaned.contains("DATAERROR") || cleaned.contains("RXERROR")) {
            return Status.DATA_ERROR;
        }
        if (cleaned.startsWith("BUFFERFULL")) {
            return Status.BUFFER_FULL;
        }
        if (cleaned.startsWith("STOPPED")) {
            return Status.STOPPED;
        }
        if (cleaned.startsWith("ERR") || cleaned.startsWith("LVRESET")
                || cleaned.startsWith("ACTALERT") || cleaned.startsWith("LPALERT")) {
            return Status.ERROR;
        }
        return null;
    }

    private static List<String> hexMessages(List<String> lines) {
        List<String> messages = new ArrayList<>();
        StringBuilder frame = null;
        int length = 0;
        for (String line : lines) {
            String cleaned = clean(line);
            if (LENGTH_LINE.matcher(cleaned).matches()) {
                addFrame(messages, frame, length);
                frame = new StringBuilder();
                length = Integer.parseInt(cleaned, 16);
            } else if (FRAME_LINE.matcher(cleaned).matches()) {
                if (frame == null) {
                    frame = new StringBuilder();
                    length = 0;
                }
                frame.append(cleaned.substring(2));
            } else if (HEX_LINE.matcher(cleaned).matches()) {
                addFrame(messages, frame, length);
                frame = null;
                messages.add(cleaned);
            }
        }
        addFrame(messages, frame, length);
        return messages;
    }

    private static void addFrame(List<String> messages, StringBuilder frame, int length) {
        if (frame == null) {
            return;
        }
        int end = length > 0 ? Math.min(frame.length(), length * 2) : frame.length();
        end -= end % 2;
        if (end > 0) {
            messages.add(frame.substring(0, end));
        }
    }

    private static void appendPart(StringBuilder result, StringBuilder part) {
        String text = part.toString().trim();
        if (!text.isEmpty()) {
            if (result.length() > 0) {
                result.append(", ");
            }
            result.append(text);
        }
        part.setLength(0);
    }

    private static String describeNegative(int code) {
        switch (code) {
            case 0x10:
                return "negative response: general reject";
            case 0x11:
                return "negative response: service not supported";
            case 0x12:
                return "negative response: sub-function not supported";
            case 0x13:
                return "negative response: wrong message length or format";
            case 0x21:
                return "negative response: busy, repeat the request";
            case 0x22:
                return "negative response: conditions not correct";
            case 0x31:
                return "negative response: request out of range";
            case 0x78:
                return "negative response: answer pending";
            default:
                return String.format(Locale.US, "negative response: code 0x%02X", code);
        }
    }
}
