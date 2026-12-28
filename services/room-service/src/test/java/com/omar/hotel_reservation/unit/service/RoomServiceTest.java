package com.omar.hotel_reservation.unit.service;

import com.omar.hotel_reservation.application.dto.request.RoomPutRequestDTO;
import com.omar.hotel_reservation.application.dto.response.HotelResponseDTO;
import com.omar.hotel_reservation.client.hotel.HotelClient;
import com.omar.hotel_reservation.domain.service.RoomService;
import com.omar.hotel_reservation.persistence.entity.Room;
import com.omar.hotel_reservation.persistence.repository.RoomRepository;
import com.omar.hotel_reservation.shared.enums.Category;
import com.omar.hotel_reservation.shared.enums.RoomStatus;
import com.omar.hotel_reservation.shared.enums.RoomType;
import com.omar.hotel_reservation.shared.enums.Status;
import com.omar.hotel_reservation.shared.mapper.RoomMapper;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RoomServiceTest {

    @InjectMocks
    private RoomService roomService;

    @Mock
    private RoomRepository roomRepository;

    @Mock
    private HotelClient hotelClient;

    @Spy
    private RoomMapper mapper;

    @Test
    @DisplayName("updateRoom changes every field that was sent")
    void updateRoom_ChangesAllFields_WhenAllAreSent() {
        when(roomRepository.findById(1L)).thenReturn(Optional.of(createRoom()));
        when(hotelClient.findHotelById(2L)).thenReturn(Optional.of(createHotel(2L)));

        roomService.updateRoom(new RoomPutRequestDTO(1L, 202, 2L, 4, RoomType.FAMILY, RoomStatus.MAINTENANCE, new BigDecimal("300.00"), "USD"));

        verify(roomRepository).save(Room.builder().id(1L).roomNumber(202).hotelId(2L).capacity(4).type(RoomType.FAMILY)
                .status(RoomStatus.MAINTENANCE).pricePerNight(new BigDecimal("300.00")).currency("USD").build());
    }

    @Test
    @DisplayName("updateRoom keeps the fields that were not sent")
    void updateRoom_KeepsOtherFields_WhenOnlyCapacityIsSent() {
        when(roomRepository.findById(1L)).thenReturn(Optional.of(createRoom()));
        when(hotelClient.findHotelById(1L)).thenReturn(Optional.of(createHotel(1L)));

        roomService.updateRoom(new RoomPutRequestDTO(1L, null, null, 3, null, null, null, null));

        Room expected = createRoom();
        expected.setCapacity(3);
        verify(roomRepository).save(expected);
    }

    @Test
    @DisplayName("updateRoom throws EntityNotFoundException when the new hotel doesn't exist")
    void updateRoom_ThrowsEntityNotFoundException_WhenHotelDoesntExist() {
        when(roomRepository.findById(1L)).thenReturn(Optional.of(createRoom()));
        when(hotelClient.findHotelById(9L)).thenReturn(Optional.empty());
        RoomPutRequestDTO request = new RoomPutRequestDTO(1L, null, 9L, null, null, null, null, null);

        assertThatExceptionOfType(EntityNotFoundException.class)
                .isThrownBy(() -> roomService.updateRoom(request))
                .withMessage("Hotel with id: 9, not found");
        verify(roomRepository, never()).save(any());
    }

    private Room createRoom(){
        return Room.builder().id(1L).roomNumber(101).hotelId(1L).capacity(2).type(RoomType.DOUBLE)
                .status(RoomStatus.AVAILABLE).pricePerNight(new BigDecimal("220.00")).currency("BRL").build();
    }

    private HotelResponseDTO createHotel(Long id){
        return new HotelResponseDTO(id, "Hotel", null, null, "Brasil", "GO", "Goiania", null, Status.ACTIVE, Category.FIVE_STAR);
    }
}
