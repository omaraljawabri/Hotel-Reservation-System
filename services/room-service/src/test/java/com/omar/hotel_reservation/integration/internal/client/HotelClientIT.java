package com.omar.hotel_reservation.integration.internal.client;

import com.omar.hotel_reservation.client.hotel.HotelClient;
import com.omar.hotel_reservation.testcontainer.AbstractIntegrationTest;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.client.circuitbreaker.NoFallbackAvailableException;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.ResourceAccessException;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static com.omar.hotel_reservation.utils.TokenUtils.bearerToken;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class HotelClientIT extends AbstractIntegrationTest {

    private static final Long SLOW_HOTEL = 504L;

    private static final List<String> TOKEN_REQUESTS = new CopyOnWriteArrayList<>();

    private static final List<String> AUTHORIZATIONS = new CopyOnWriteArrayList<>();

    private static final HttpServer SERVER = startServer();

    private static volatile boolean slowToken;

    @Autowired
    private HotelClient hotelClient;

    @Autowired
    private CircuitBreakerRegistry circuitBreakerRegistry;

    @Autowired
    private OAuth2AuthorizedClientService authorizedClientService;

    @Autowired
    private MockMvc mockMvc;

    @DynamicPropertySource
    static void server(DynamicPropertyRegistry registry){
        String url = "http://localhost:" + SERVER.getAddress().getPort();
        registry.add("spring.cloud.discovery.client.simple.instances.hotel-service[0].uri", () -> url);
        registry.add("spring.http.clients.read-timeout", () -> "500ms");
        registry.add("spring.http.serviceclient.hotel-service.read-timeout", () -> "500ms");
        registry.add("KEYCLOAK_TOKEN_URI", () -> url + "/token");
    }

    @AfterEach
    void clearContext(){
        SecurityContextHolder.clearContext();
        TOKEN_REQUESTS.clear();
        AUTHORIZATIONS.clear();
        slowToken = false;
        authorizedClientService.removeAuthorizedClient("keycloak", "room-service");
        circuitBreakerRegistry.getAllCircuitBreakers().forEach(CircuitBreaker::reset);
    }

    @Test
    @DisplayName("requests use one token of the service, whoever the user is, and 404 becomes empty")
    void findHotelById_UsesServiceToken_WhenUsersAreDifferent() {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("ana", null));
        assertThat(hotelClient.findHotelById(1L)).hasValueSatisfying(hotel -> assertThat(hotel.name()).isEqualTo("Hotel"));

        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("bia", null));
        assertThat(hotelClient.findHotelById(2L)).isEmpty();

        assertThat(TOKEN_REQUESTS).singleElement().asString().contains("grant_type=client_credentials");
        assertThat(AUTHORIZATIONS).containsExactly("Bearer service-token", "Bearer service-token");
    }

    @Test
    @DisplayName("createRoom returns 503 and stops calling hotel-service when it keeps failing")
    void createRoom_Returns503AndOpensCircuit_WhenHotelServiceFails() throws Exception {
        for (int i = 0; i < 10; i++) {
            mockMvc.perform(post("/api/v1/room").header("Authorization", bearerToken("ADMIN"))
                            .contentType(MediaType.APPLICATION_JSON).content("""
                                    {"roomNumber": 900, "hotelId": 503, "capacity": 2, "type": "DOUBLE", "status": "AVAILABLE", "pricePerNight": 175.50, "currency": "BRL"}
                                    """))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.statusCode").value(503));
        }

        assertThat(AUTHORIZATIONS).hasSize(5);
    }

    @Test
    @DisplayName("requests keep being made when hotel-service refuses them")
    void findHotelById_KeepsCircuitClosed_WhenRequestIsRefused() {
        for (int i = 0; i < 10; i++) {
            assertThatExceptionOfType(NoFallbackAvailableException.class).isThrownBy(() -> hotelClient.findHotelById(400L));
        }

        assertThat(AUTHORIZATIONS).hasSize(10);
    }

    @Test
    @DisplayName("request is interrupted when hotel-service takes too long")
    void findHotelById_IsInterrupted_WhenHotelServiceIsSlow() {
        assertThatExceptionOfType(NoFallbackAvailableException.class).isThrownBy(() -> hotelClient.findHotelById(SLOW_HOTEL))
                .withCauseInstanceOf(ResourceAccessException.class);
    }

    @Test
    @DisplayName("request is interrupted when keycloak takes too long to issue the token")
    void findHotelById_IsInterrupted_WhenKeycloakIsSlow() {
        slowToken = true;

        assertThatExceptionOfType(NoFallbackAvailableException.class).isThrownBy(() -> hotelClient.findHotelById(1L));

        assertThat(AUTHORIZATIONS).isEmpty();
    }

    @Test
    @DisplayName("simultaneous requests don't wait for each other when hotel-service is slow")
    void findHotelById_DoesNotQueue_WhenRequestsAreSimultaneous() throws Exception {
        long start = System.nanoTime();
        try (ExecutorService executor = Executors.newFixedThreadPool(30)) {
            executor.invokeAll(Collections.nCopies(30, () -> hotelClient.findHotelById(SLOW_HOTEL)));
        }

        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofMillis(1500));
    }

    @Test
    @DisplayName("a new token is requested after the current one is refused")
    void findHotelById_RequestsNewToken_WhenTokenIsRefused() {
        assertThatExceptionOfType(NoFallbackAvailableException.class).isThrownBy(() -> hotelClient.findHotelById(401L));

        assertThat(hotelClient.findHotelById(1L)).isPresent();
        assertThat(TOKEN_REQUESTS).hasSize(2);
    }

    private static HttpServer startServer(){
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            server.createContext("/token", exchange -> {
                TOKEN_REQUESTS.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                if (slowToken) {
                    sleep();
                }
                respond(exchange, 200, """
                        {"access_token": "service-token", "token_type": "Bearer", "expires_in": 300}
                        """);
            });
            server.createContext("/api/v1/hotel/", exchange -> {
                AUTHORIZATIONS.add(exchange.getRequestHeaders().getFirst("Authorization"));
                String path = exchange.getRequestURI().getPath();
                String id = path.substring(path.lastIndexOf('/') + 1);
                if (id.equals(String.valueOf(SLOW_HOTEL))) {
                    sleep();
                }
                int status = Map.of("1", 200, "400", 400, "401", 401, "503", 503).getOrDefault(id, 404);
                respond(exchange, status, status == 200 ? """
                        {"id": 1, "name": "Hotel", "status": "ACTIVE", "category": "FIVE_STAR"}
                        """ : "{}");
            });
            server.setExecutor(Executors.newCachedThreadPool());
            server.start();
            return server;
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static void sleep(){
        try {
            Thread.sleep(2000);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private static void respond(HttpExchange exchange, int status, String json) throws IOException {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }
}
