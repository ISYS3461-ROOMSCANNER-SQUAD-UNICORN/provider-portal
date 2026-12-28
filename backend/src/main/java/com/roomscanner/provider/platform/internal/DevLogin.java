package com.roomscanner.provider.platform.internal;

import java.io.IOException;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Local stand-in until S1's login exists: every visitor counts as the receptionist of
 * DEV_PROVIDER_ID. Off by default, and the app refuses to start with it outside local or test.
 * TODO #137: delete this class once login sets the provider.
 */
@Component
class DevLogin {
    private final String providerId;

    DevLogin(Environment environment, @Value("${app.dev.provider-id:}") String providerId) {
        if (!providerId.isBlank() && !environment.acceptsProfiles(Profiles.of("local", "test"))) {
            throw new IllegalStateException("DEV_PROVIDER_ID is allowed only in local or test profiles");
        }
        this.providerId = providerId;
    }

    /** Not a bean itself: Spring Boot would then also run it outside the security chain. */
    Filter filter() {
        return new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                    FilterChain chain) throws ServletException, IOException {
                if (!providerId.isBlank() && SecurityContextHolder.getContext().getAuthentication() == null) {
                    var context = SecurityContextHolder.createEmptyContext();
                    context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                            providerId, null, AuthorityUtils.createAuthorityList("ROLE_RECEPTIONIST")));
                    SecurityContextHolder.setContext(context);
                }
                chain.doFilter(request, response);
            }
        };
    }
}
