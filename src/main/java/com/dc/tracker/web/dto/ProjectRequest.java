package com.dc.tracker.web.dto;

import java.time.LocalDate;

import com.dc.tracker.model.Priority;
import com.dc.tracker.model.Status;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Body of POST/PUT /api/projects. Cross-field rules are checked in ProjectController. */
public record ProjectRequest(
        @NotBlank(message = "Choose a system") String system,
        @NotBlank(message = "Project name is required") @Size(max = 150) String name,
        @Size(max = 4000) String about,
        @NotNull(message = "Choose a valid status") Status status,
        @NotNull(message = "Choose a valid priority") Priority priority,
        LocalDate startDate,
        LocalDate targetDate,
        @Size(max = 1000) String pendingReason,
        @Size(max = 1000) String nextAction,
        @Size(max = 2000) String lastUpdate,
        @Size(max = 4000) String remarks) {
}
