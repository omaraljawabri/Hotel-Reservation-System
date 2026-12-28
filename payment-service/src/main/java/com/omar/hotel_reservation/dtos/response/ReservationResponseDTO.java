package com.omar.hotel_reservation.dtos.response;

import com.omar.hotel_reservation.utils.ReservationStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

public record ReservationResponseDTO(
        Long id,
        Long hotelId,
        Long roomId,
        UUID userId,
        LocalDate checkInDate,
        LocalDate checkOutDate,
        LocalDateTime bookingDate,
        LocalDateTime cancellationDate,
        ReservationStatus status,
        GuestResponseDTO guest
) {
}
