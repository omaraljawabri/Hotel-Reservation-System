package com.omar.hotel_reservation.integration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.reactive.server.WebTestClient;

import static com.omar.hotel_reservation.utils.TokenUtils.bearerToken;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
class GatewayServiceApplicationIT {

    @Autowired
    private WebTestClient webTestClient;

    @Test
    @DisplayName("routes return 401 when there is no token")
    void route_ReturnsUnauthorized_WhenThereIsNoToken() {
        webTestClient.get().uri("/api/v1/hotel/1").exchange().expectStatus().isUnauthorized();
    }

    @Test
    @DisplayName("hotel creation returns 403 when user is not ADMIN")
    void createHotel_ReturnsForbidden_WhenUserIsNotAdmin() {
        webTestClient.post().uri("/api/v1/hotel").header("Authorization", bearerToken("USER"))
                .exchange().expectStatus().isForbidden();
    }

    @Test
    @DisplayName("valid token reaches the route, which has no instance available")
    void route_ReturnsServiceUnavailable_WhenTokenIsValid() {
        webTestClient.get().uri("/api/v1/hotel/1").header("Authorization", bearerToken("USER"))
                .exchange().expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    @DisplayName("documentation lists every service")
    void swaggerConfig_ListsServices_WhenRequested() {
        webTestClient.get().uri("/v3/api-docs/swagger-config").exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.urls.length()").isEqualTo(5);
    }
}
