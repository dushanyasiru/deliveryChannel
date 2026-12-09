package com.dc.tracker.model;

import java.util.List;
import java.util.regex.Pattern;

/** Built-in systems. The live list is kept in the workbook's "Systems" sheet and managed from the app. */
public final class Systems {

    /** Fallback system: cannot be removed; rows with an unknown system land here. */
    public static final String OTHERS = "Others";

    /** Used when a new workbook is created, or an old workbook has no Systems sheet. */
    public static final List<String> DEFAULTS = List.of(
            "Main Switch", "WePay", "Prime", "Google Pay", "Capex", "Check-Deposit", "API-Server", OTHERS);

    /** Positive filter for system names: letters, digits, spaces and . , & ( ) / _ + - only (no markup characters). */
    public static final Pattern NAME_PATTERN = Pattern.compile("^[\\p{L}\\p{N} .,&()/_+-]+$");

    public static final String NAME_RULE =
            "System name may only contain letters, numbers, spaces and . , & ( ) / _ + -";

    public static boolean isValidName(String name) {
        return name != null && NAME_PATTERN.matcher(name).matches();
    }

    private Systems() {
    }
}
