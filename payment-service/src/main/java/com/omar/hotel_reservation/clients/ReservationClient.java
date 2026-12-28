package com.omar.hotel_reservation.clients;

import com.omar.hotel_reservation.dtos.request.ReservationRequestDTO;
import com.omar.hotel_reservation.dtos.response.ReservationResponseDTO;
import org.springframework.security.oauth2.client.annotation.ClientRegistrationId;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PutExchange;

import java.util.Optional;

@HttpExchange("/api/v1/reservation")
@ClientRegistrationId("keycloak")
public interface ReservationClient {

    @GetExchange("/{id}")
    Optional<ReservationResponseDTO> findReservationById(@PathVariable("id") Long id);

    @PutExchange
    void updateReservation(@RequestBody ReservationRequestDTO reservationRequestDTO);
}
