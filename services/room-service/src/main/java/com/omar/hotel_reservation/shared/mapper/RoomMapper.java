package com.omar.hotel_reservation.shared.mapper;

import com.omar.hotel_reservation.application.dto.request.RoomPutRequestDTO;
import com.omar.hotel_reservation.application.dto.request.RoomRequestDTO;
import com.omar.hotel_reservation.application.dto.response.HotelResponseDTO;
import com.omar.hotel_reservation.application.dto.response.RoomResponseDTO;
import com.omar.hotel_reservation.persistence.entity.Room;
import org.springframework.stereotype.Service;

import java.util.Optional;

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

    public void updateRoom(RoomPutRequestDTO roomPutRequestDTO, Room room){
        Optional.ofNullable(roomPutRequestDTO.roomNumber()).ifPresent(room::setRoomNumber);
        Optional.ofNullable(roomPutRequestDTO.hotelId()).ifPresent(room::setHotelId);
        Optional.ofNullable(roomPutRequestDTO.capacity()).ifPresent(room::setCapacity);
        Optional.ofNullable(roomPutRequestDTO.type()).ifPresent(room::setType);
        Optional.ofNullable(roomPutRequestDTO.status()).ifPresent(room::setStatus);
        Optional.ofNullable(roomPutRequestDTO.pricePerNight()).ifPresent(room::setPricePerNight);
        Optional.ofNullable(roomPutRequestDTO.currency()).ifPresent(room::setCurrency);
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
