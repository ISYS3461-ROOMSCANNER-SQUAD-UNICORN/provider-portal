package com.roomscanner.provider.platform.internal;

import java.io.IOException;
import java.util.UUID;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.roomscanner.provider.platform.ApiError;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;

/** CP's own door: only /partner/v1/**, only with CP's signed pass. */
@Configuration(proxyBeanMethods = false)
class PartnerSecurityConfiguration {
    private static final Logger log = LoggerFactory.getLogger(PartnerSecurityConfiguration.class);
    // TODO #140 (CP integration): confirm with CP the scope it sends for search and the 403 FORBIDDEN code.
    private static final String CP_SCOPE = "SCOPE_CP_SERVICE";

    private final ObjectMapper json;

    PartnerSecurityConfiguration(ObjectMapper json) { this.json = json; }

    @Bean
    @Order(1) // before the website chain, which matches every path
    SecurityFilterChain partnerSecurity(HttpSecurity http,
            @Value("${app.cp.public-key:}") String cpPublicKey) throws Exception {
        AuthenticationEntryPoint noValidPass = (request, response, error) ->
                reply(response, HttpStatus.UNAUTHORIZED, "A valid CP service token is required", error);
        AccessDeniedHandler notAllowed = (request, response, error) ->
                reply(response, HttpStatus.FORBIDDEN, "This token does not allow this request", error);
        return http
                .securityMatcher("/partner/v1/**")
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers(HttpMethod.POST, "/partner/v1/providers/search").hasAuthority(CP_SCOPE)
                        .requestMatchers(HttpMethod.GET, "/partner/v1/branches/*/rooms", "/partner/v1/rooms/*")
                                .hasAuthority(CP_SCOPE)
                        .requestMatchers(HttpMethod.POST, "/partner/v1/bookings/quote").hasAuthority(CP_SCOPE)
                        .requestMatchers(HttpMethod.POST, "/partner/v1/bookings",
                                "/partner/v1/bookings/{bookingId}/cancellation-requests").hasAuthority(CP_SCOPE)
                        .requestMatchers(HttpMethod.GET, "/partner/v1/bookings/{bookingId}",
                                "/partner/v1/customers/{customerId}/bookings").hasAuthority(CP_SCOPE)
                        .anyRequest().denyAll())
                .oauth2ResourceServer(server -> server
                        .jwt(jwt -> jwt.decoder(CpPassDecoder.create(cpPublicKey)))
                        .authenticationEntryPoint(noValidPass)
                        .accessDeniedHandler(notAllowed))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(noValidPass).accessDeniedHandler(notAllowed))
                .csrf(AbstractHttpConfigurer::disable) // no browser and no cookies on this path
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .build();
    }

    /** CP always gets the same message. The real reason goes to our log only, never the token. */
    private void reply(HttpServletResponse response, HttpStatus status, String message, Exception reason)
            throws IOException {
        String correlationId = "req-" + UUID.randomUUID();
        log.warn("Refused partner request {}: {}", correlationId, reason.getMessage());
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        json.writeValue(response.getOutputStream(), new ApiError(status.name(), message, correlationId, null));
    }
}
