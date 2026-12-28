package com.omar.hotel_reservation.clients;

import com.omar.hotel_reservation.dtos.request.RoomRequestDTO;
import com.omar.hotel_reservation.dtos.response.RoomResponseDTO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;

import java.util.Optional;

@FeignClient(
        name = "room-service",
        url = "${hotel-reservation.gateway.url}/api/v1/room",
        dismiss404 = true
)
public interface RoomClient {

    @GetMapping("/{id}")
    Optional<RoomResponseDTO> findRoomById(@PathVariable("id") Long id);

    @PutMapping
    RoomResponseDTO updateRoom(@RequestBody RoomRequestDTO roomRequestDTO);

}
