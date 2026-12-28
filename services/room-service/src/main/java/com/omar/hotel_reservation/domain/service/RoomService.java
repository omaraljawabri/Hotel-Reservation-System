package com.omar.hotel_reservation.domain.service;

import com.omar.hotel_reservation.application.dto.request.RoomPutRequestDTO;
import com.omar.hotel_reservation.application.dto.request.RoomRequestDTO;
import com.omar.hotel_reservation.application.dto.response.HotelResponseDTO;
import com.omar.hotel_reservation.application.dto.response.RoomResponseDTO;
import com.omar.hotel_reservation.client.hotel.HotelClient;
import com.omar.hotel_reservation.persistence.entity.Room;
import com.omar.hotel_reservation.persistence.repository.RoomRepository;
import com.omar.hotel_reservation.shared.enums.RoomStatus;
import com.omar.hotel_reservation.shared.enums.RoomType;
import com.omar.hotel_reservation.shared.mapper.RoomMapper;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class RoomService {

    private final RoomRepository roomRepository;
    private final HotelClient hotelClient;
    private final RoomMapper mapper;

    public RoomResponseDTO createRoom(RoomRequestDTO roomRequestDTO) {
        HotelResponseDTO hotel = hotelClient.findHotelById(roomRequestDTO.hotelId())
                .orElseThrow(() -> new EntityNotFoundException(String.format("Hotel with id: %d, not found", roomRequestDTO.hotelId())));
        Room roomSaved = roomRepository.save(mapper.toRoom(roomRequestDTO));
        return mapper.toRoomResponse(roomSaved, hotel);
    }

    public Page<Room> findRoomsByHotelId(Long hotelId, int page, int quantity) {
        if (hotelClient.findHotelById(hotelId).isEmpty()) {
            throw new EntityNotFoundException(String.format("Hotel with id: %d, not found", hotelId));
        }
        return roomRepository.findAllByHotelId(hotelId, PageRequest.of(page, quantity));
    }

    public List<Room> findRoomsAvailableByHotelId(Long hotelId) {
        if (hotelClient.findHotelById(hotelId).isEmpty()){
            throw new EntityNotFoundException(String.format("Hotel with id: %d, not found", hotelId));
        }
        return roomRepository.findAllByHotelIdAndStatus(hotelId, RoomStatus.AVAILABLE);
    }

    public RoomResponseDTO updateRoom(RoomPutRequestDTO roomPutRequestDTO) {
        Room room = roomRepository.findById(roomPutRequestDTO.id())
                .orElseThrow(() -> new EntityNotFoundException(String.format("Room with id: %d, not found", roomPutRequestDTO.id())));
        Long hotelId = roomPutRequestDTO.hotelId() != null ? roomPutRequestDTO.hotelId() : room.getHotelId();
        HotelResponseDTO hotel = hotelClient.findHotelById(hotelId)
                .orElseThrow(() -> new EntityNotFoundException(String.format("Hotel with id: %d, not found", hotelId)));
        Room roomValidated = validateFields(roomPutRequestDTO, room);
        roomRepository.save(roomValidated);
        return mapper.toRoomResponse(roomValidated, hotel);
    }

    private Room validateFields(RoomPutRequestDTO roomPutRequestDTO, Room room){
        if (roomPutRequestDTO.hotelId() != null){
            room.setHotelId(roomPutRequestDTO.hotelId());
        }
        if (roomPutRequestDTO.roomNumber() != null){
            room.setRoomNumber(roomPutRequestDTO.roomNumber());
        }
        if(roomPutRequestDTO.capacity() != null){
            room.setCapacity(roomPutRequestDTO.capacity());
        }
        if (roomPutRequestDTO.type() != null){
            room.setType(roomPutRequestDTO.type());
        }
        if (roomPutRequestDTO.status() != null){
            room.setStatus(roomPutRequestDTO.status());
        }
        if (roomPutRequestDTO.pricePerNight() != null){
            room.setPricePerNight(roomPutRequestDTO.pricePerNight());
        }
        if (roomPutRequestDTO.currency() != null){
            room.setCurrency(roomPutRequestDTO.currency());
        }
        return room;
    }

    public Room findById(Long id) {
        return roomRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(String.format("Room with id: %d, not found", id)));
    }

    public List<Room> findAllByIds(List<Long> ids) {
        return roomRepository.findAllById(ids);
    }

    public Page<Room> findAllPaginated(int page, int quantity){
        return roomRepository.findAll(PageRequest.of(page, quantity));
    }

    public List<Room> findRoomsByType(RoomType type) {
        return roomRepository.findAllByType(type);
    }
}
