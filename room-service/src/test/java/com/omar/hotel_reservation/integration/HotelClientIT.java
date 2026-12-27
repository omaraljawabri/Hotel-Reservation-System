package com.omar.hotel_reservation.integration;

import com.omar.hotel_reservation.clients.HotelClient;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

class HotelClientIT extends AbstractIntegrationTest {

    private static final List<String> TOKEN_REQUESTS = new CopyOnWriteArrayList<>();

    private static final List<String> AUTHORIZATIONS = new CopyOnWriteArrayList<>();

    private static final HttpServer SERVER = startServer();

    @Autowired
    private HotelClient hotelClient;

    @DynamicPropertySource
    static void server(DynamicPropertyRegistry registry){
        String url = "http://localhost:" + SERVER.getAddress().getPort();
        registry.add("GATEWAY_URL", () -> url);
        registry.add("KEYCLOAK_TOKEN_URI", () -> url + "/token");
    }

    @AfterEach
    void clearContext(){
        SecurityContextHolder.clearContext();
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

    private static HttpServer startServer(){
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            server.createContext("/token", exchange -> {
                TOKEN_REQUESTS.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                respond(exchange, 200, """
                        {"access_token": "service-token", "token_type": "Bearer", "expires_in": 300}
                        """);
            });
            server.createContext("/api/v1/hotel/", exchange -> {
                AUTHORIZATIONS.add(exchange.getRequestHeaders().getFirst("Authorization"));
                boolean exists = exchange.getRequestURI().getPath().endsWith("/1");
                respond(exchange, exists ? 200 : 404, exists ? """
                        {"id": 1, "name": "Hotel", "status": "ACTIVE", "category": "FIVE_STAR"}
                        """ : "{}");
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
