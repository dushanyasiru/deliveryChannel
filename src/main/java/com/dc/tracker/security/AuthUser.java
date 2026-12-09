package com.dc.tracker.security;

/**
 * The logged-in user, rebuilt from the JWT on every request.
 * Injected into controllers with @AuthenticationPrincipal.
 */
public record AuthUser(String username, Role role) {
}
