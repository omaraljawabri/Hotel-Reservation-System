package com.omar.hotel_reservation.clients;

import com.omar.hotel_reservation.dtos.request.RoomRequestDTO;
import com.omar.hotel_reservation.dtos.response.RoomResponseDTO;
import org.springframework.security.oauth2.client.annotation.ClientRegistrationId;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PutExchange;

import java.util.Optional;

@HttpExchange("/api/v1/room")
@ClientRegistrationId("keycloak")
public interface RoomClient {

    @GetExchange("/{id}")
    Optional<RoomResponseDTO> findRoomById(@PathVariable("id") Long id);

    @PutExchange
    void updateRoom(@RequestBody RoomRequestDTO roomRequestDTO);

}
