package com.omar.hotel_reservation.integration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = "spring.cloud.config.enabled=false")
class DiscoveryServiceApplicationIT {

    @Test
    @DisplayName("context loads")
    void contextLoads() {
    }
}
