package com.rajeshkawali.security;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.time.Instant;

/**
 * Module 18 - Security.
 *
 * <p>Every endpoint built in Modules 1-17 stays open (as their own docs already say), so this
 * module doesn't retroactively lock down sixteen already-documented "just curl it" APIs. What
 * it secures is its own new resource family, {@code /api/v1/secure/**}, with two real,
 * independently-usable authentication mechanisms: a JWT bearer token issued by
 * {@code POST /api/v1/auth/token}, or a pre-shared {@code X-API-Key} header for
 * machine-to-machine callers who don't want a login step.
 */
@Configuration
@EnableWebSecurity
@EnableConfigurationProperties({JwtProperties.class, SecurityProperties.class})
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, JwtService jwtService, SecurityProperties securityProperties)
            throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/v1/secure/**").authenticated()
                        .anyRequest().permitAll())
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint((request, response, ex) ->
                                writeJsonError(response, 401, "Unauthorized", request.getRequestURI()))
                        .accessDeniedHandler((request, response, ex) ->
                                writeJsonError(response, 403, "Forbidden", request.getRequestURI())))
                .addFilterBefore(new JwtAuthenticationFilter(jwtService), UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(new ApiKeyAuthenticationFilter(securityProperties), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    private static void writeJsonError(jakarta.servlet.http.HttpServletResponse response, int status, String error, String path)
            throws java.io.IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("""
                {"timestamp":"%s","status":%d,"error":"%s",\
                "message":"Provide a valid Bearer JWT (POST /api/v1/auth/token) or an X-API-Key header.",\
                "path":"%s"}\
                """.formatted(Instant.now(), status, error, path));
    }
}
