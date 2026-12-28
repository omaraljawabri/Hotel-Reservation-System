package com.omar.hotel_reservation.dtos.response;

import com.omar.hotel_reservation.utils.RoomType;

import java.math.BigDecimal;

public record AvailableRoomResponseDTO(
        Long id,
        Integer roomNumber,
        Long hotelId,
        Integer capacity,
        RoomType type,
        BigDecimal pricePerNight,
        BigDecimal totalAmount,
        String currency
) {
}
