package com.omar.hotel_reservation.application.dto.response;

import com.omar.hotel_reservation.shared.enums.PaymentMethod;
import com.omar.hotel_reservation.shared.enums.PaymentStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record PaymentResponseDTO(
        Long id,
        Long reservationId,
        UUID userId,
        BigDecimal amount,
        String currency,
        LocalDateTime paymentDate,
        PaymentMethod paymentMethod,
        PaymentStatus status,
        ReservationResponseDTO reservation,
        RoomResponseDTO room
) {
}
