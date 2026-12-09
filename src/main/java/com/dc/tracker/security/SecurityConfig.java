package com.dc.tracker.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import jakarta.servlet.http.HttpServletResponse;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final JwtAuthFilter jwtAuthFilter;

    public SecurityConfig(JwtAuthFilter jwtAuthFilter) {
        this.jwtAuthFilter = jwtAuthFilter;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable())                 // stateless JWT API, no CSRF cookie
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/auth/login").permitAll()
                // any logged-in user can read
                .requestMatchers(HttpMethod.GET, "/api/**").authenticated()
                // every change (POST/PUT/DELETE) needs the editor login
                .requestMatchers("/api/**").hasRole(Role.EDITOR.name())
                // the React app + its assets
                .anyRequest().permitAll())
            .exceptionHandling(ex -> ex
                // 401 when there is no valid token, 403 when a viewer tries to change data
                .authenticationEntryPoint((request, response, authEx) ->
                    response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Not logged in"))
                .accessDeniedHandler((request, response, deniedEx) ->
                    response.sendError(HttpServletResponse.SC_FORBIDDEN, "Your login is view-only")))
            .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
            .httpBasic(h -> h.disable())
            .formLogin(f -> f.disable());
        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /** The two logins; usernames and passwords both come from the external application.properties. */
    @Bean
    public InMemoryUserDetailsManager users(
            PasswordEncoder encoder,
            @Value("${app.users.viewer.username}") String viewerUsername,
            @Value("${app.users.viewer.password}") String viewerPassword,
            @Value("${app.users.editor.username}") String editorUsername,
            @Value("${app.users.editor.password}") String editorPassword) {
        if (viewerUsername.isBlank() || editorUsername.isBlank()
                || viewerUsername.equalsIgnoreCase(editorUsername)) {
            throw new IllegalStateException(
                    "app.users.viewer.username and app.users.editor.username must be set and different");
        }
        return new InMemoryUserDetailsManager(
                User.withUsername(viewerUsername.trim()).password(encoder.encode(viewerPassword)).roles(Role.VIEWER.name()).build(),
                User.withUsername(editorUsername.trim()).password(encoder.encode(editorPassword)).roles(Role.EDITOR.name()).build());
    }
}
