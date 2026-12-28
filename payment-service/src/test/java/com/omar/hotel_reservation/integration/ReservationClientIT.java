package com.omar.hotel_reservation.integration;

import com.omar.hotel_reservation.clients.ReservationClient;
import com.omar.hotel_reservation.dtos.request.ReservationRequestDTO;
import com.omar.hotel_reservation.utils.ReservationStatus;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.client.circuitbreaker.NoFallbackAvailableException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

class ReservationClientIT extends AbstractIntegrationTest {

    private static final ReservationRequestDTO RESERVATION = new ReservationRequestDTO(1L, ReservationStatus.CONFIRMED, new BigDecimal("351.00"), "BRL");

    private static final List<String> UPDATES = new CopyOnWriteArrayList<>();

    private static volatile int updateStatus;

    private static final HttpServer SERVER = startServer();

    @Autowired
    private ReservationClient reservationClient;

    @DynamicPropertySource
    static void server(DynamicPropertyRegistry registry){
        String url = "http://localhost:" + SERVER.getAddress().getPort();
        registry.add("spring.cloud.discovery.client.simple.instances.reservation-service[0].uri", () -> url);
        registry.add("KEYCLOAK_TOKEN_URI", () -> url + "/token");
    }

    @BeforeEach
    void setup(){
        UPDATES.clear();
    }

    @Test
    @DisplayName("updateReservation sends the reservation to reservation-service")
    void updateReservation_SendsReservation_WhenServiceIsAvailable() {
        updateStatus = 200;

        reservationClient.updateReservation(RESERVATION);

        assertThat(UPDATES).singleElement().asString().contains("\"id\":1", "\"status\":\"CONFIRMED\"", "\"expectedTotalAmount\":351.00");
    }

    @Test
    @DisplayName("updateReservation isn't repeated when reservation-service is unavailable")
    void updateReservation_IsSentOnce_WhenServiceIsUnavailable() {
        updateStatus = 503;

        assertThatExceptionOfType(NoFallbackAvailableException.class).isThrownBy(() -> reservationClient.updateReservation(RESERVATION));

        assertThat(UPDATES).hasSize(1);
    }

    private static HttpServer startServer(){
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            server.createContext("/token", exchange -> respond(exchange, 200, """
                    {"access_token": "service-token", "token_type": "Bearer", "expires_in": 300}
                    """));
            server.createContext("/api/v1/reservation", exchange -> {
                UPDATES.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                respond(exchange, updateStatus, "{}");
            });
            server.start();
            return server;
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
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
