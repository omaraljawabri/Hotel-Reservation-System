package com.omar.hotel_reservation.integration;

import com.omar.hotel_reservation.utils.TokenUtils;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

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
    @DisplayName("routes return 401 when the token wasn't issued for this API")
    void route_ReturnsUnauthorized_WhenAudienceIsNotTheApi() {
        webTestClient.get().uri("/api/v1/hotel/1")
                .header("Authorization", bearerToken(TokenUtils.USER_ID, "ADMIN", TokenUtils.ISSUER, "account"))
                .exchange().expectStatus().isUnauthorized();
    }

    @Test
    @DisplayName("services without a route aren't reachable by their names")
    void route_ReturnsNotFound_WhenServiceHasNoRoute() {
        webTestClient.get().uri("/config-service/room-service/default").header("Authorization", bearerToken("ADMIN"))
                .exchange().expectStatus().isNotFound();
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
                .expectBody().jsonPath("$.urls.length()").isEqualTo(4);
    }

    @DynamicPropertySource
    static void jwkSetUri(DynamicPropertyRegistry registry){
        registry.add("KEYCLOAK_JWK_SET_URI", TokenUtils::jwkSetUri);
    }
}
