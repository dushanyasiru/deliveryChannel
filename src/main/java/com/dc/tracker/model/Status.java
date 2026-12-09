package com.dc.tracker.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/** Project status. Serialised (JSON and Excel) by its label, e.g. "Ongoing". */
public enum Status {
    ONGOING("Ongoing"),
    PENDING("Pending"),
    COMPLETED("Completed");

    private final String label;

    Status(String label) {
        this.label = label;
    }

    @JsonValue
    public String label() {
        return label;
    }

    /** Case-insensitive lookup by label; null if unknown. */
    @JsonCreator
    public static Status fromLabel(String text) {
        if (text == null) return null;
        for (Status s : values()) {
            if (s.label.equalsIgnoreCase(text.trim())) return s;
        }
        return null;
    }
}
