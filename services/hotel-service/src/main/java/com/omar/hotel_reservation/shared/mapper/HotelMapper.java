package com.omar.hotel_reservation.shared.mapper;

import com.omar.hotel_reservation.application.dto.request.HotelRequestDTO;
import com.omar.hotel_reservation.persistence.entity.Hotel;
import org.springframework.stereotype.Service;

@Service
public class HotelMapper {

    public Hotel toHotel(HotelRequestDTO hotelRequestDTO){
        return Hotel.builder()
                .name(hotelRequestDTO.name())
                .description(hotelRequestDTO.description())
                .country(hotelRequestDTO.country())
                .state(hotelRequestDTO.state())
                .address(hotelRequestDTO.address())
                .city(hotelRequestDTO.city())
                .postalCode(hotelRequestDTO.postalCode())
                .category(hotelRequestDTO.category())
                .status(hotelRequestDTO.status())
                .build();
    }
}
