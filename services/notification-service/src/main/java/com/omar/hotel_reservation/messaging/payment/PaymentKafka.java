package com.omar.hotel_reservation.messaging.payment;

import com.omar.hotel_reservation.producers.payment.PaymentMethod;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PaymentKafka(
        String firstName,
        String lastName,
        String email,
        PaymentMethod method,
        BigDecimal amount,
        String currency,
        LocalDateTime paymentDate,
        String hotelName,
        Integer roomNumber
) {
}
