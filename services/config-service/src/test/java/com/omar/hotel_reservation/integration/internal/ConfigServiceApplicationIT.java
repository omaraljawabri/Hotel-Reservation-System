package com.omar.hotel_reservation.integration.internal;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.config.environment.Environment;
import org.springframework.cloud.config.server.environment.EnvironmentRepository;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class ConfigServiceApplicationIT {

    @Autowired
    private EnvironmentRepository environmentRepository;

    @ParameterizedTest
    @ValueSource(strings = {"discovery", "gateway", "hotel", "notification", "payment", "reservation", "room"})
    @DisplayName("every service receives its own file and the common one, with unresolved secrets")
    void findOne_ReturnsPlaceholders_WhenServiceIsConfigured(String service) {
        Environment environment = environmentRepository.findOne(service + "-service", "default", null);

        assertThat(environment.getPropertySources()).hasSize(2);
        assertThat(environment.getPropertySources().getLast().getSource()
                .get("spring.security.oauth2.resourceserver.jwt.jwk-set-uri")).asString().startsWith("${KEYCLOAK_JWK_SET_URI:");
    }
}
