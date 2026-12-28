package com.omar.hotel_reservation.integration;

import com.omar.hotel_reservation.clients.RoomClient;
import com.omar.hotel_reservation.dtos.request.RoomRequestDTO;
import com.omar.hotel_reservation.utils.RoomStatus;
import com.omar.hotel_reservation.utils.RoomType;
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
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

class RoomClientIT extends AbstractIntegrationTest {

    private static final RoomRequestDTO ROOM = new RoomRequestDTO(1L, 101, 1L, 2, RoomType.DOUBLE, RoomStatus.OCCUPIED);

    private static final List<String> UPDATES = new CopyOnWriteArrayList<>();

    private static volatile int updateStatus;

    private static final HttpServer SERVER = startServer();

    @Autowired
    private RoomClient roomClient;

    @DynamicPropertySource
    static void server(DynamicPropertyRegistry registry){
        String url = "http://localhost:" + SERVER.getAddress().getPort();
        registry.add("spring.cloud.discovery.client.simple.instances.room-service[0].uri", () -> url);
        registry.add("KEYCLOAK_TOKEN_URI", () -> url + "/token");
    }

    @BeforeEach
    void setup(){
        UPDATES.clear();
    }

    @Test
    @DisplayName("updateRoom sends the room to room-service")
    void updateRoom_SendsRoom_WhenServiceIsAvailable() {
        updateStatus = 200;

        roomClient.updateRoom(ROOM);

        assertThat(UPDATES).singleElement().asString().contains("\"id\":1", "\"status\":\"OCCUPIED\"");
    }

    @Test
    @DisplayName("updateRoom isn't repeated when room-service is unavailable")
    void updateRoom_IsSentOnce_WhenServiceIsUnavailable() {
        updateStatus = 503;

        assertThatExceptionOfType(NoFallbackAvailableException.class).isThrownBy(() -> roomClient.updateRoom(ROOM));

        assertThat(UPDATES).hasSize(1);
    }

    private static HttpServer startServer(){
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            server.createContext("/token", exchange -> respond(exchange, 200, """
                    {"access_token": "service-token", "token_type": "Bearer", "expires_in": 300}
                    """));
            server.createContext("/api/v1/room", exchange -> {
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
