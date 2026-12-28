package com.omar.hotel_reservation.dtos.request;

import com.omar.hotel_reservation.utils.ReservationStatus;

import java.math.BigDecimal;

public record ReservationRequestDTO(
        Long id,
        ReservationStatus status,
        BigDecimal expectedTotalAmount,
        String expectedCurrency
) {
}
