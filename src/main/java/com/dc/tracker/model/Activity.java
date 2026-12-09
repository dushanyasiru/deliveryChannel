package com.dc.tracker.model;

import java.time.LocalDate;

/**
 * One row of the "Activities" sheet: a dated event such as a deployment or change window.
 * {@code project} holds a project name (blank when not linked) so it is easy to type in Excel.
 */
public record Activity(
        String id,
        LocalDate date,
        String system,
        String title,
        String project,
        String notes) {

    public Activity withProject(String newProject) {
        return new Activity(id, date, system, title, newProject, notes);
    }
}
