package com.omar.hotel_reservation.application.dto.response;

import com.omar.hotel_reservation.shared.enums.RoomStatus;
import com.omar.hotel_reservation.shared.enums.RoomType;

import java.math.BigDecimal;

public record RoomResponseDTO(
        Long id,
        Integer roomNumber,
        Long hotelId,
        Integer capacity,
        RoomType type,
        RoomStatus status,
        BigDecimal pricePerNight,
        String currency
) {
}
