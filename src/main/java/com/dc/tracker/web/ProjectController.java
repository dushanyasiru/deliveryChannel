package com.dc.tracker.web;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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

import com.dc.tracker.model.Project;
import com.dc.tracker.model.Status;
import com.dc.tracker.security.AuthUser;
import com.dc.tracker.store.WorkbookStore;
import com.dc.tracker.web.dto.ProjectRequest;

import jakarta.validation.Valid;

/** Reads are open to any login; POST/PUT/DELETE are editor-only (see SecurityConfig). */
@RestController
@RequestMapping("/api/projects")
public class ProjectController {

    private final WorkbookStore store;

    public ProjectController(WorkbookStore store) {
        this.store = store;
    }

    @GetMapping
    public List<Project> list() {
        return store.projects();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Project create(@Valid @RequestBody ProjectRequest req, @AuthenticationPrincipal AuthUser user) {
        return store.saveProject(toProject(WorkbookStore.newId(), req, user, store));
    }

    @PutMapping("/{id}")
    public Project update(@PathVariable String id, @Valid @RequestBody ProjectRequest req,
                          @AuthenticationPrincipal AuthUser user) {
        if (store.findProject(id).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found - it may have been deleted");
        }
        return store.saveProject(toProject(id, req, user, store));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        if (!store.deleteProject(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found - it may have been deleted");
        }
    }

    private static Project toProject(String id, ProjectRequest req, AuthUser user, WorkbookStore store) {
        String system = store.canonicalSystem(req.system());
        if (system == null) {
            throw badRequest("Choose a valid system");
        }
        String pendingReason = trim(req.pendingReason());
        if (req.status() == Status.PENDING && pendingReason.isEmpty()) {
            throw badRequest("Pending reason is required when the status is Pending");
        }
        if (req.status() != Status.PENDING) {
            pendingReason = "";
        }
        if (req.startDate() != null && req.targetDate() != null && req.targetDate().isBefore(req.startDate())) {
            throw badRequest("Target date cannot be before the start date");
        }
        return new Project(id, system, req.name().trim(), trim(req.about()), req.status(), req.priority(),
                req.startDate(), req.targetDate(), pendingReason, trim(req.nextAction()),
                trim(req.lastUpdate()), trim(req.remarks()), LocalDateTime.now().withNano(0), user.username());
    }

    static String trim(String s) {
        return s == null ? "" : s.trim();
    }

    static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
