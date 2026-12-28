package com.omar.hotel_reservation.messaging.payment;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PaymentKafka(
        Long paymentId,
        Long reservationId,
        String firstName,
        String lastName,
        String email,
        String method,
        BigDecimal amount,
        String currency,
        LocalDateTime paymentDate,
        String hotelName,
        Integer roomNumber
) {
}
