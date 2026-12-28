package com.omar.hotel_reservation.application.dto.response;

import com.omar.hotel_reservation.shared.enums.Status;

import java.math.BigDecimal;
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
        Status status,
        BigDecimal totalAmount,
        String currency,
        LocalDateTime expiresAt,
        GuestResponseDTO guest,
        HotelResponseDTO hotel,
        RoomResponseDTO room
) {
}
