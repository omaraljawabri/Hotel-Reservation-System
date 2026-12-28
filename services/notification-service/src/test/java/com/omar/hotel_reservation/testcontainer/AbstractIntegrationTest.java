package com.omar.hotel_reservation.testcontainer;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.mongodb.MongoDBContainer;

@SpringBootTest
@AutoConfigureMockMvc
public abstract class AbstractIntegrationTest {

    @ServiceConnection
    static final MongoDBContainer mongodb = new MongoDBContainer("mongo:8.3.18");

    @ServiceConnection
    public static final KafkaContainer kafka = new KafkaContainer("apache/kafka:4.4.0");

    static {
        mongodb.start();
        kafka.start();
    }
}
