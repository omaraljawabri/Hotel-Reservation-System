package com.omar.hotel_reservation.application.dto.response;

import com.omar.hotel_reservation.shared.enums.HotelCategory;
import com.omar.hotel_reservation.shared.enums.HotelStatus;

public record HotelResponseDTO(
        Long id,
        String name,
        String description,
        String address,
        String country,
        String state,
        String city,
        String postalCode,
        HotelStatus status,
        HotelCategory category
) {
}
