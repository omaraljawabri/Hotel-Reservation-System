package com.omar.hotel_reservation.client.hotel;

import com.omar.hotel_reservation.application.dto.response.HotelResponseDTO;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

import java.util.List;
import java.util.Optional;

@HttpExchange("/api/v1/hotel")
public interface HotelClient {

    @GetExchange("/{id}")
    Optional<HotelResponseDTO> findHotelById(@PathVariable("id") Long id);

    @GetExchange("/batch?ids={ids}")
    List<HotelResponseDTO> findHotelsByIds(@PathVariable("ids") List<Long> ids);
}
