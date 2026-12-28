package com.omar.hotel_reservation.client.reservation;

import com.omar.hotel_reservation.application.dto.response.ReservationResponseDTO;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

import java.util.Optional;

@HttpExchange("/api/v1/reservation")
public interface ReservationClient {

    @GetExchange("/{id}")
    Optional<ReservationResponseDTO> findReservationById(@PathVariable("id") Long id);
}
