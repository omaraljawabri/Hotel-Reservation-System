package com.omar.hotel_reservation.configuration;

import com.omar.hotel_reservation.client.hotel.HotelClient;
import com.omar.hotel_reservation.client.reservation.ReservationClient;
import com.omar.hotel_reservation.client.room.RoomClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.oauth2.client.web.client.OAuth2ClientHttpRequestInterceptor;
import org.springframework.web.client.support.NotFoundRestClientAdapterDecorator;
import org.springframework.web.client.support.RestClientHttpServiceGroupConfigurer;
import org.springframework.web.service.registry.ImportHttpServices;

@Configuration
@ImportHttpServices(group = "hotel-service", types = HotelClient.class)
@ImportHttpServices(group = "room-service", types = RoomClient.class)
@ImportHttpServices(group = "reservation-service", types = ReservationClient.class)
public class HttpClientConfig {

    @Bean
    public RestClientHttpServiceGroupConfigurer tokenConfigurer(OAuth2ClientHttpRequestInterceptor serviceTokenInterceptor) {
        return groups -> groups.forEachClient((group, client) -> client.requestInterceptor(serviceTokenInterceptor));
    }

    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    public RestClientHttpServiceGroupConfigurer notFoundConfigurer() {
        return groups -> groups.forEachGroup((group, client, proxyFactory) ->
                proxyFactory.exchangeAdapterDecorator(NotFoundRestClientAdapterDecorator::new));
    }
}
