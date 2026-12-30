package com.roomscanner.provider.platform.internal;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;

@Configuration(proxyBeanMethods = false)
class SecurityConfiguration {
    @Bean
    SecurityFilterChain scaffoldSecurity(HttpSecurity http, JwtDecoder loginTokens) throws Exception {
        return http
                .csrf(csrf -> csrf
                        .csrfTokenRepository(new org.springframework.security.web.csrf.CookieCsrfTokenRepository())
                        .ignoringRequestMatchers(
                                "/api/v1/accounts/registrations",
                                "/api/v1/accounts/activations",
                                "/api/v1/accounts/activation-resends",
                                "/api/v1/auth/login"))
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers("/api/v1/bookings/**", "/api/v1/properties/**").hasRole("RECEPTIONIST")
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/accounts/registrations",
                                "/api/v1/accounts/activations",
                                "/api/v1/accounts/activation-resends",
                                "/api/v1/auth/login").permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/health",
                                "/api/v1/reference/countries", "/api/v1/cities").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/ratings", "/api/v1/ratings/comments")
                                .hasRole("RECEPTIONIST")
                        .anyRequest().denyAll())
                .oauth2ResourceServer(server -> server.jwt(jwt -> jwt
                        .decoder(loginTokens)
                        .jwtAuthenticationConverter(SecurityConfiguration::receptionist)))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .build();
    }

    /** Every logged-in account is a hotel's receptionist. The account ID becomes the principal's name. */
    private static JwtAuthenticationToken receptionist(Jwt token) {
        return new JwtAuthenticationToken(token, AuthorityUtils.createAuthorityList("ROLE_RECEPTIONIST"));
    }

    @Bean
    UserDetailsService scaffoldUsers() {
        // Stops Spring from making its own demo user. Real logins use the login token.
        return new InMemoryUserDetailsManager();
    }
}
