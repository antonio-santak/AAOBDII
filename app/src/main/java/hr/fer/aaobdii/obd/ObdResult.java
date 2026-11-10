package hr.fer.aaobdii.obd;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class ObdResult {
    public final String title;
    public final String note;
    public final List<Reading> readings;

    public ObdResult(String title, String note, List<Reading> readings) {
        this.title = title;
        this.note = note;
        this.readings = Collections.unmodifiableList(new ArrayList<>(readings));
    }
}
