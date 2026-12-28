package com.omar.hotel_reservation.application.dto.response;

import com.omar.hotel_reservation.shared.enums.Category;
import com.omar.hotel_reservation.shared.enums.Status;

public record HotelResponseDTO(
        Long id,
        String name,
        String description,
        String address,
        String country,
        String state,
        String city,
        String postalCode,
        Status status,
        Category category
) {
}
