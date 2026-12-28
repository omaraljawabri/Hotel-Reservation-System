package com.omar.hotel_reservation.clients;

import com.omar.hotel_reservation.dtos.response.HotelResponseDTO;
import org.springframework.security.oauth2.client.annotation.ClientRegistrationId;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

import java.util.Optional;

@HttpExchange("/api/v1/hotel")
@ClientRegistrationId("keycloak")
public interface HotelClient {

    @GetExchange("/{id}")
    Optional<HotelResponseDTO> findHotelById(@PathVariable("id") Long id);
}
