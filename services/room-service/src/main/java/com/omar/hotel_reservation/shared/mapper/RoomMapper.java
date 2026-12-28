package com.omar.hotel_reservation.shared.mapper;

import com.omar.hotel_reservation.application.dto.request.RoomRequestDTO;
import com.omar.hotel_reservation.application.dto.response.HotelResponseDTO;
import com.omar.hotel_reservation.application.dto.response.RoomResponseDTO;
import com.omar.hotel_reservation.persistence.entity.Room;
import org.springframework.stereotype.Service;

@Service
public class RoomMapper {

    public Room toRoom(RoomRequestDTO roomRequestDTO){
        return Room.builder()
                .roomNumber(roomRequestDTO.roomNumber())
                .hotelId(roomRequestDTO.hotelId())
                .capacity(roomRequestDTO.capacity())
                .type(roomRequestDTO.type())
                .status(roomRequestDTO.status())
                .pricePerNight(roomRequestDTO.pricePerNight())
                .currency(roomRequestDTO.currency())
                .build();
    }

    public RoomResponseDTO toRoomResponse(Room room, HotelResponseDTO hotelResponseDTO){
        return RoomResponseDTO.builder()
                .id(room.getId())
                .roomNumber(room.getRoomNumber())
                .capacity(room.getCapacity())
                .type(room.getType())
                .status(room.getStatus())
                .pricePerNight(room.getPricePerNight())
                .currency(room.getCurrency())
                .hotel(hotelResponseDTO)
                .build();
    }
}
