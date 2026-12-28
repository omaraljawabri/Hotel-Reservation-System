package com.omar.hotel_reservation.shared.mapper;

import com.omar.hotel_reservation.application.dto.request.HotelPutRequestDTO;
import com.omar.hotel_reservation.application.dto.request.HotelRequestDTO;
import com.omar.hotel_reservation.persistence.entity.Hotel;
import org.springframework.stereotype.Service;

import java.util.Optional;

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

    public void updateHotel(HotelPutRequestDTO hotelPutRequestDTO, Hotel hotel){
        Optional.ofNullable(hotelPutRequestDTO.name()).ifPresent(hotel::setName);
        Optional.ofNullable(hotelPutRequestDTO.description()).ifPresent(hotel::setDescription);
        Optional.ofNullable(hotelPutRequestDTO.address()).ifPresent(hotel::setAddress);
        Optional.ofNullable(hotelPutRequestDTO.country()).ifPresent(hotel::setCountry);
        Optional.ofNullable(hotelPutRequestDTO.state()).ifPresent(hotel::setState);
        Optional.ofNullable(hotelPutRequestDTO.city()).ifPresent(hotel::setCity);
        Optional.ofNullable(hotelPutRequestDTO.postalCode()).ifPresent(hotel::setPostalCode);
        Optional.ofNullable(hotelPutRequestDTO.status()).ifPresent(hotel::setStatus);
        Optional.ofNullable(hotelPutRequestDTO.category()).ifPresent(hotel::setCategory);
    }
}
