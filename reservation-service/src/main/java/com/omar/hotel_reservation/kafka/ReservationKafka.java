package com.omar.hotel_reservation.kafka;

import java.time.LocalDate;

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
        LocalDate checkOutDate
) {
}
