package com.dc.tracker.web;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.dc.tracker.security.AuthUser;
import com.dc.tracker.security.JwtService;
import com.dc.tracker.security.Role;
import com.dc.tracker.web.dto.LoginRequest;
import com.dc.tracker.web.dto.LoginResponse;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final String BAD_LOGIN = "Invalid username or password";

    private final InMemoryUserDetailsManager users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;

    public AuthController(InMemoryUserDetailsManager users, PasswordEncoder encoder, JwtService jwt) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
    }

    /** Exchange username + password for a token. */
    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest req) {
        UserDetails user;
        try {
            user = users.loadUserByUsername(req.username().trim().toLowerCase());
        } catch (UsernameNotFoundException e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, BAD_LOGIN);
        }
        if (!encoder.matches(req.password(), user.getPassword())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, BAD_LOGIN);
        }
        Role role = user.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_" + Role.EDITOR.name())) ? Role.EDITOR : Role.VIEWER;
        AuthUser authUser = new AuthUser(user.getUsername(), role);
        return new LoginResponse(jwt.generate(authUser), authUser.username(), role.name());
    }

    /** Who am I? Used by the frontend to restore a session on page load. */
    @GetMapping("/me")
    public Map<String, String> me(@AuthenticationPrincipal AuthUser user) {
        if (user == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not logged in");
        }
        return Map.of("username", user.username(), "role", user.role().name());
    }
}
