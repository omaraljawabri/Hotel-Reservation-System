package com.omar.hotel_reservation.unit.service;

import com.omar.hotel_reservation.application.dto.request.HotelPutRequestDTO;
import com.omar.hotel_reservation.domain.service.HotelService;
import com.omar.hotel_reservation.persistence.entity.Hotel;
import com.omar.hotel_reservation.persistence.repository.HotelRepository;
import com.omar.hotel_reservation.shared.enums.Category;
import com.omar.hotel_reservation.shared.enums.Status;
import com.omar.hotel_reservation.shared.mapper.HotelMapper;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HotelServiceTest {

    @InjectMocks
    private HotelService hotelService;

    @Mock
    private HotelRepository hotelRepository;

    @Spy
    private HotelMapper mapper;

    @Test
    @DisplayName("updateHotel keeps the fields that were not sent")
    void updateHotel_KeepsOtherFields_WhenOnlyStatusIsSent() {
        when(hotelRepository.findById(1L)).thenReturn(Optional.of(createHotel()));
        when(hotelRepository.save(any(Hotel.class))).then(returnsFirstArg());

        Hotel hotel = hotelService.updateHotel(
                new HotelPutRequestDTO(1L, null, null, null, null, null, null, null, Status.MAINTENANCE, null));

        Hotel expected = createHotel();
        expected.setStatus(Status.MAINTENANCE);
        assertThat(hotel).isEqualTo(expected);
    }

    @Test
    @DisplayName("updateHotel changes every field that was sent")
    void updateHotel_ChangesAllFields_WhenAllAreSent() {
        when(hotelRepository.findById(1L)).thenReturn(Optional.of(createHotel()));
        when(hotelRepository.save(any(Hotel.class))).then(returnsFirstArg());

        Hotel hotel = hotelService.updateHotel(new HotelPutRequestDTO(1L, "New hotel", "Pool", "Street 2", "Portugal", "LX",
                "Lisboa", "1000-001", Status.MAINTENANCE, Category.ONE_STAR));

        assertThat(hotel).isEqualTo(Hotel.builder().id(1L).name("New hotel").description("Pool").address("Street 2").country("Portugal")
                .state("LX").city("Lisboa").postalCode("1000-001").status(Status.MAINTENANCE).category(Category.ONE_STAR).build());
    }

    @Test
    @DisplayName("findById throws EntityNotFoundException when hotel doesn't exist")
    void findById_ThrowsEntityNotFoundException_WhenHotelDoesntExist() {
        when(hotelRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatExceptionOfType(EntityNotFoundException.class)
                .isThrownBy(() -> hotelService.findById(1L));
    }

    private Hotel createHotel(){
        return Hotel.builder().id(1L).name("Hotel").description("Sea view").address("Street 1").country("Brasil")
                .state("GO").city("Goiania").postalCode("74000-000").status(Status.ACTIVE).category(Category.FIVE_STAR).build();
    }
}
