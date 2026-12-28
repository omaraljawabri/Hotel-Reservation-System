package com.omar.hotel_reservation.dtos.request;

import com.omar.hotel_reservation.utils.ReservationStatus;

public record ReservationRequestDTO(
        Long id,
        ReservationStatus status
) {
}
