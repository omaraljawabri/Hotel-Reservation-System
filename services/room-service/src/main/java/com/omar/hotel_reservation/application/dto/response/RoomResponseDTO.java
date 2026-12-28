package com.omar.hotel_reservation.application.dto.response;

import com.omar.hotel_reservation.shared.enums.RoomStatus;
import com.omar.hotel_reservation.shared.enums.RoomType;
import lombok.Builder;

import java.math.BigDecimal;

@Builder
public record RoomResponseDTO(
        Long id,
        Integer roomNumber,
        Integer capacity,
        RoomType type,
        RoomStatus status,
        BigDecimal pricePerNight,
        String currency,
        HotelResponseDTO hotel
) {
}
