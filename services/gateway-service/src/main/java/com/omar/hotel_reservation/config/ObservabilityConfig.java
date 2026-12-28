package com.omar.hotel_reservation.config;

import io.micrometer.observation.ObservationPredicate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.observation.ClientRequestObservationContext;
import org.springframework.http.server.reactive.observation.ServerRequestObservationContext;

@Configuration
public class ObservabilityConfig {

    // The health checks and the metrics are called every few seconds and would hide the real requests
    @Bean
    public ObservationPredicate ignoreActuator(){
        return (name, context) -> !(context instanceof ServerRequestObservationContext request
                && request.getCarrier().getPath().value().startsWith("/actuator"));
    }

    // The registry is also consulted every few seconds
    @Bean
    public ObservationPredicate ignoreEureka(){
        return (name, context) -> !(context instanceof ClientRequestObservationContext request && request.getCarrier() != null
                && request.getCarrier().getURI().getPath().startsWith("/eureka"));
    }
}
