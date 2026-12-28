package com.omar.hotel_reservation.messaging.reservation;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record ReservationKafka(
        Long reservationId,
        String firstName,
        String lastName,
        String email,
        Integer roomNumber,
        String hotelName,
        String country,
        String state,
        String city,
        LocalDate checkInDate,
        LocalDate checkOutDate,
        LocalDateTime expiresAt
) {
}
