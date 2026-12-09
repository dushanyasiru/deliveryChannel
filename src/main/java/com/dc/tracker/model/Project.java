package com.dc.tracker.model;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** One row of the "Projects" sheet. */
public record Project(
        String id,
        String system,
        String name,
        String about,
        Status status,
        Priority priority,
        LocalDate startDate,
        LocalDate targetDate,
        String pendingReason,
        String nextAction,
        String lastUpdate,
        String remarks,
        LocalDateTime updatedAt,
        String updatedBy) {
}
