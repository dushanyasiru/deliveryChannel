package com.dc.tracker.web;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.dc.tracker.model.Activity;
import com.dc.tracker.store.WorkbookStore;
import com.dc.tracker.web.dto.ActivityRequest;

import jakarta.validation.Valid;

/** Reads are open to any login; POST/PUT/DELETE are editor-only (see SecurityConfig). */
@RestController
@RequestMapping("/api/activities")
public class ActivityController {

    private final WorkbookStore store;

    public ActivityController(WorkbookStore store) {
        this.store = store;
    }

    @GetMapping
    public List<Activity> list() {
        return store.activities();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Activity create(@Valid @RequestBody ActivityRequest req) {
        return store.saveActivity(toActivity(WorkbookStore.newId(), req, store));
    }

    @PutMapping("/{id}")
    public Activity update(@PathVariable String id, @Valid @RequestBody ActivityRequest req) {
        if (store.findActivity(id).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Activity not found - it may have been deleted");
        }
        return store.saveActivity(toActivity(id, req, store));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        if (!store.deleteActivity(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Activity not found - it may have been deleted");
        }
    }

    private static Activity toActivity(String id, ActivityRequest req, WorkbookStore store) {
        String system = store.canonicalSystem(req.system());
        if (system == null) {
            throw ProjectController.badRequest("Choose a valid system");
        }
        return new Activity(id, req.date(), system, req.title().trim(),
                ProjectController.trim(req.project()), ProjectController.trim(req.notes()));
    }
}
