package com.omar.hotel_reservation.testcontainer;

import com.omar.hotel_reservation.utils.TokenUtils;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
public abstract class AbstractIntegrationTest {

    @ServiceConnection
    public static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17.12-alpine");

    @ServiceConnection
    public static final KafkaContainer kafka = new KafkaContainer("apache/kafka:4.4.0");

    static {
        postgres.start();
        kafka.start();
    }

    @DynamicPropertySource
    static void jwkSetUri(DynamicPropertyRegistry registry){
        registry.add("KEYCLOAK_JWK_SET_URI", TokenUtils::jwkSetUri);
    }
}
