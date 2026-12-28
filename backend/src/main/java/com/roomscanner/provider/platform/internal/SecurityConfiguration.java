package com.roomscanner.provider.platform.internal;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;

@Configuration(proxyBeanMethods = false)
class SecurityConfiguration {
    @Bean
    SecurityFilterChain scaffoldSecurity(HttpSecurity http, DevLogin devLogin) throws Exception {
        return http
                .csrf(csrf -> csrf.csrfTokenRepository(new org.springframework.security.web.csrf.CookieCsrfTokenRepository()))
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers(HttpMethod.GET, 
                                "/actuator/health",
                                "/api/v1/reference/countries",
                                "/api/v1/cities",
                                "/api/v1/properties/**" // TEMP (An)
                        ).permitAll()
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/properties/**" // TEMP (An)
                        ).permitAll()
                        .requestMatchers(HttpMethod.PUT, 
                                "/api/v1/properties/**" // TEMP (An)
                        ).permitAll()

                        .requestMatchers("/api/v1/bookings/**").hasRole("RECEPTIONIST")
                        .requestMatchers(HttpMethod.GET, "/actuator/health",
                                "/api/v1/reference/countries").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/ratings", "/api/v1/ratings/comments")
                                .hasRole("RECEPTIONIST")
                        .anyRequest().denyAll())
                .addFilterBefore(devLogin.filter(), AnonymousAuthenticationFilter.class)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(AbstractHttpConfigurer::disable) // TEMP (An)
                .requestCache(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .build();
    }

    @Bean
    UserDetailsService scaffoldUsers() {
        // No generated demo login. S1 supplies the real authentication implementation.
        return new InMemoryUserDetailsManager();
    }
}
