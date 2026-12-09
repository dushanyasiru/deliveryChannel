package com.dc.tracker.web.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Body of POST/PUT /api/activities. {@code project} is a project name, or blank. */
public record ActivityRequest(
        @NotNull(message = "Date is required") LocalDate date,
        @NotBlank(message = "Choose a system") String system,
        @NotBlank(message = "Activity is required") @Size(max = 200) String title,
        @Size(max = 150) String project,
        @Size(max = 2000) String notes) {
}
