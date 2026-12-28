package com.omar.hotel_reservation.configuration.security;

import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.security.OAuthFlow;
import io.swagger.v3.oas.annotations.security.OAuthFlows;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

@EnableWebSecurity
@Configuration
@SecurityScheme(
        name = "securityConfig",
        type = SecuritySchemeType.OAUTH2,
        flows = @OAuthFlows(authorizationCode = @OAuthFlow(
                authorizationUrl = "${spring.security.oauth2.resourceserver.jwt.issuer-uri}/protocol/openid-connect/auth",
                tokenUrl = "${spring.security.oauth2.resourceserver.jwt.issuer-uri}/protocol/openid-connect/token"
        ))
)
public class SecurityConfigurations {

    private static final String RESERVATION_READ = "reservation:read";
    private static final String RESERVATION_READ_ALL = "reservation:read-all";

    private static final String[] AUTH_WHITE_LIST = {
            "/v3/api-docs/**",
            "/swagger-ui/**",
            "/actuator/health/**",
            "/actuator/prometheus"
    };

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> authorize
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(AUTH_WHITE_LIST).permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/reservation").hasAuthority("reservation:create")
                        .requestMatchers(HttpMethod.POST, "/api/v1/reservation/cancel/**").hasAuthority("reservation:cancel")
                        .requestMatchers(HttpMethod.PUT, "/api/v1/reservation").hasAuthority("reservation:update")
                        .requestMatchers("/api/v1/reservation/available-rooms").hasAuthority("room:read")
                        .requestMatchers("/api/v1/reservation/user/**").hasAllAuthorities(RESERVATION_READ, RESERVATION_READ_ALL)
                        .requestMatchers("/api/v1/reservation/me/**").hasAuthority(RESERVATION_READ)
                        .requestMatchers("/api/v1/reservation/**").hasAnyAuthority(RESERVATION_READ, RESERVATION_READ_ALL)
                        .anyRequest().authenticated()
                )
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()))
                .build();
    }
}
