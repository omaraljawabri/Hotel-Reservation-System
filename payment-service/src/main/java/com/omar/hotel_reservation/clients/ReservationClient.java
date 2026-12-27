package com.omar.hotel_reservation.clients;

import com.omar.hotel_reservation.dtos.request.ReservationRequestDTO;
import com.omar.hotel_reservation.dtos.response.ReservationResponseDTO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;

import java.util.Optional;

@FeignClient(
        name = "reservation-client",
        url = "${hotel-reservation.gateway.url}/api/v1/reservation",
        dismiss404 = true
)
public interface ReservationClient {

    @GetMapping("/{id}")
    Optional<ReservationResponseDTO> findReservationById(@PathVariable("id") Long id);

    @PutMapping
    void updateReservation(@RequestBody ReservationRequestDTO reservationRequestDTO);
}
