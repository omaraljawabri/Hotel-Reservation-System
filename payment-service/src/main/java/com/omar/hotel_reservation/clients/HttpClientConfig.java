package com.omar.hotel_reservation.clients;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.web.client.support.OAuth2RestClientHttpServiceGroupConfigurer;
import org.springframework.web.client.support.NotFoundRestClientAdapterDecorator;
import org.springframework.web.client.support.RestClientHttpServiceGroupConfigurer;
import org.springframework.web.service.registry.ImportHttpServices;

// Each group has the name of the service in Eureka, which is used to find its address
@Configuration
@ImportHttpServices(group = "hotel-service", types = HotelClient.class)
@ImportHttpServices(group = "room-service", types = RoomClient.class)
@ImportHttpServices(group = "reservation-service", types = ReservationClient.class)
public class HttpClientConfig {

    @Bean
    public RestClientHttpServiceGroupConfigurer tokenConfigurer(OAuth2AuthorizedClientManager authorizedClientManager) {
        return OAuth2RestClientHttpServiceGroupConfigurer.from(authorizedClientManager);
    }

    // Applied before the circuit breaker, so that 404 becomes an empty response and isn't handled as a failure
    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    public RestClientHttpServiceGroupConfigurer notFoundConfigurer() {
        return groups -> groups.forEachGroup((group, client, proxyFactory) ->
                proxyFactory.exchangeAdapterDecorator(NotFoundRestClientAdapterDecorator::new));
    }
}
