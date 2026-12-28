package com.omar.hotel_reservation.client.room;

import com.omar.hotel_reservation.application.dto.response.RoomResponseDTO;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

import java.util.List;
import java.util.Optional;

@HttpExchange("/api/v1/room")
public interface RoomClient {

    @GetExchange("/{id}")
    Optional<RoomResponseDTO> findRoomById(@PathVariable("id") Long id);

    @GetExchange("/batch?ids={ids}")
    List<RoomResponseDTO> findRoomsByIds(@PathVariable("ids") List<Long> ids);

    @GetExchange("/available/{hotel-id}")
    List<RoomResponseDTO> findRoomsInOperation(@PathVariable("hotel-id") Long hotelId);
}
