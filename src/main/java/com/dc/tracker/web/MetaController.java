package com.dc.tracker.web;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.dc.tracker.model.Priority;
import com.dc.tracker.model.Status;
import com.dc.tracker.store.WorkbookStore;

/** The fixed lists the frontend needs for dropdowns and grouping. */
@RestController
public class MetaController {

    private final WorkbookStore store;

    public MetaController(WorkbookStore store) {
        this.store = store;
    }

    @GetMapping("/api/meta")
    public Map<String, Object> meta() {
        return Map.of(
                "systems", store.systems(),
                "statuses", labels(Status.values()),
                "priorities", labels(Priority.values()),
                "workbook", store.fileName());
    }

    private static List<String> labels(Status[] values) {
        return Arrays.stream(values).map(Status::label).toList();
    }

    private static List<String> labels(Priority[] values) {
        return Arrays.stream(values).map(Priority::label).toList();
    }
}
