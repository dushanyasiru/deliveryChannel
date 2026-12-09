package com.dc.tracker.store;

/** The workbook could not be replaced - usually because it is open in Excel. */
public class WorkbookLockedException extends RuntimeException {

    public WorkbookLockedException(String fileName, Throwable cause) {
        super("Could not save: close " + fileName + " in Excel and try again", cause);
    }
}
