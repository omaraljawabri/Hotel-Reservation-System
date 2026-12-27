package com.omar.hotel_reservation.unit.service;

import com.omar.hotel_reservation.clients.HotelClient;
import com.omar.hotel_reservation.clients.RoomClient;
import com.omar.hotel_reservation.clients.UserClient;
import com.omar.hotel_reservation.dtos.request.ReservationRequestDTO;
import com.omar.hotel_reservation.dtos.request.RoomRequestDTO;
import com.omar.hotel_reservation.dtos.response.HotelResponseDTO;
import com.omar.hotel_reservation.dtos.response.RoomResponseDTO;
import com.omar.hotel_reservation.dtos.response.UserResponseDTO;
import com.omar.hotel_reservation.entities.Reservation;
import com.omar.hotel_reservation.entities.Status;
import com.omar.hotel_reservation.exceptions.BusinessException;
import com.omar.hotel_reservation.exceptions.EntityDoesntBelongException;
import com.omar.hotel_reservation.kafka.CancelReservationProducer;
import com.omar.hotel_reservation.kafka.ConfirmReservationProducer;
import com.omar.hotel_reservation.mappers.ReservationMapper;
import com.omar.hotel_reservation.repositories.ReservationRepository;
import com.omar.hotel_reservation.services.ReservationService;
import com.omar.hotel_reservation.services.SystemTokenService;
import com.omar.hotel_reservation.utils.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReservationServiceTest {

    private static final LocalDate CHECK_IN = LocalDate.now().plusDays(10);

    @InjectMocks
    private ReservationService reservationService;

    @Mock
    private ReservationRepository repository;

    @Mock
    private UserClient userClient;

    @Mock
    private HotelClient hotelClient;

    @Mock
    private RoomClient roomClient;

    @Mock
    private ConfirmReservationProducer confirmReservationProducer;

    @Mock
    private CancelReservationProducer cancelReservationProducer;

    @Mock
    private SystemTokenService systemTokenService;

    @Spy
    private ReservationMapper mapper;

    @BeforeEach
    void setup(){
        lenient().when(userClient.findUserById(eq(1L), any())).thenReturn(Optional.of(
                new UserResponseDTO(1L, "Ana", "Silva", "ana@example.com", UserRole.USER, true)));
        lenient().when(hotelClient.findHotelById(eq(1L), any())).thenReturn(Optional.of(new HotelResponseDTO(1L, "Hotel", null,
                null, "Brasil", "GO", "Goiania", null, HotelStatus.ACTIVE, HotelCategory.FIVE_STAR)));
        lenient().when(repository.save(any(Reservation.class))).then(returnsFirstArg());
    }

    @Test
    @DisplayName("createReservation saves a pending reservation and reserves the room")
    void createReservation_ReservesRoom_WhenRoomIsAvailable() {
        mockRoom(1L, RoomStatus.AVAILABLE);

        assertThat(reservationService.createReservation(createRequest()).status()).isEqualTo(Status.PENDING);
        verify(roomClient).updateRoom(argThat((RoomRequestDTO room) -> room.status() == RoomStatus.RESERVED), any());
    }

    @Test
    @DisplayName("createReservation throws BusinessException when room is not available")
    void createReservation_ThrowsBusinessException_WhenRoomIsNotAvailable() {
        mockRoom(1L, RoomStatus.OCCUPIED);

        assertThatExceptionOfType(BusinessException.class)
                .isThrownBy(() -> reservationService.createReservation(createRequest()));
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("createReservation throws EntityDoesntBelongException when room belongs to another hotel")
    void createReservation_ThrowsEntityDoesntBelongException_WhenRoomBelongsToAnotherHotel() {
        mockRoom(2L, RoomStatus.AVAILABLE);

        assertThatExceptionOfType(EntityDoesntBelongException.class)
                .isThrownBy(() -> reservationService.createReservation(createRequest()));
    }

    @Test
    @DisplayName("cancelReservation cancels the reservation and releases the room")
    void cancelReservation_ReleasesRoom_WhenReservationHasNotStarted() {
        mockRoom(1L, RoomStatus.RESERVED);
        Reservation reservation = createReservation(CHECK_IN);
        when(repository.findById(1L)).thenReturn(Optional.of(reservation));

        reservationService.cancelReservation(1L, 1L);

        assertThat(reservation.getStatus()).isEqualTo(Status.CANCELLED);
        verify(roomClient).updateRoom(argThat((RoomRequestDTO room) -> room.status() == RoomStatus.AVAILABLE), any());
    }

    @Test
    @DisplayName("cancelReservation throws BusinessException when check in is today")
    void cancelReservation_ThrowsBusinessException_WhenReservationHasStarted() {
        when(repository.findById(1L)).thenReturn(Optional.of(createReservation(LocalDate.now())));

        assertThatExceptionOfType(BusinessException.class)
                .isThrownBy(() -> reservationService.cancelReservation(1L, 1L));
    }

    private void mockRoom(Long hotelId, RoomStatus status){
        when(roomClient.findRoomById(eq(1L), any())).thenReturn(Optional.of(
                new RoomResponseDTO(1L, 101, hotelId, 2, RoomType.DOUBLE, status)));
    }

    private ReservationRequestDTO createRequest(){
        return new ReservationRequestDTO(1L, 1L, 1L, CHECK_IN, CHECK_IN.plusDays(2));
    }

    private Reservation createReservation(LocalDate checkIn){
        return Reservation.builder().id(1L).hotelId(1L).roomId(1L).userId(1L).checkInDate(checkIn)
                .checkOutDate(checkIn.plusDays(2)).status(Status.PENDING).build();
    }
}
