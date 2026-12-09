package com.dc.tracker.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/** Project priority, most urgent first. Serialised by its label, e.g. "High". */
public enum Priority {
    CRITICAL("Critical"),
    HIGH("High"),
    MEDIUM("Medium"),
    LOW("Low");

    private final String label;

    Priority(String label) {
        this.label = label;
    }

    @JsonValue
    public String label() {
        return label;
    }

    /** Case-insensitive lookup by label; null if unknown. */
    @JsonCreator
    public static Priority fromLabel(String text) {
        if (text == null) return null;
        for (Priority p : values()) {
            if (p.label.equalsIgnoreCase(text.trim())) return p;
        }
        return null;
    }
}
