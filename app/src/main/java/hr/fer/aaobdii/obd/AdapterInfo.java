package hr.fer.aaobdii.obd;

public final class AdapterInfo {
    public final String identity;
    public final String description;
    public final String voltage;
    public final String chip;

    public AdapterInfo(String identity, String description, String voltage, String chip) {
        this.identity = identity;
        this.description = description;
        this.voltage = voltage;
        this.chip = chip;
    }

    public boolean isRecognized() {
        return Elm327.isElm(identity) || Elm327.isElm(chip);
    }

    public String summary() {
        StringBuilder text = new StringBuilder();
        if (isRecognized()) {
            text.append(identity);
        } else {
            text.append("adapter kompatibilan s ELM327");
            if (!identity.isEmpty()) {
                text.append(" (").append(identity).append(')');
            }
        }
        if (!chip.isEmpty()) {
            text.append(", ").append(chip);
        }
        if (!voltage.isEmpty()) {
            text.append(", ").append(voltage);
        }
        return text.toString();
    }
}
