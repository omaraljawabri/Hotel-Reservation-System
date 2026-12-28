package com.omar.hotel_reservation.unit.service;

import java.util.List;
import java.util.stream.LongStream;
import com.omar.hotel_reservation.application.dto.request.ReservationRequestDTO;
import com.omar.hotel_reservation.application.dto.response.HotelResponseDTO;
import com.omar.hotel_reservation.application.dto.response.ReservationResponseDTO;
import com.omar.hotel_reservation.application.dto.response.RoomResponseDTO;
import com.omar.hotel_reservation.client.hotel.HotelClient;
import com.omar.hotel_reservation.client.room.RoomClient;
import com.omar.hotel_reservation.configuration.security.AuthenticatedUser;
import com.omar.hotel_reservation.domain.service.ReservationService;
import com.omar.hotel_reservation.messaging.reservation.CancelReservationProducer;
import com.omar.hotel_reservation.messaging.reservation.ConfirmReservationProducer;
import com.omar.hotel_reservation.messaging.reservation.ExpireReservationProducer;
import com.omar.hotel_reservation.persistence.entity.Reservation;
import com.omar.hotel_reservation.persistence.repository.ReservationRepository;
import com.omar.hotel_reservation.shared.enums.*;
import com.omar.hotel_reservation.shared.exception.BusinessException;
import com.omar.hotel_reservation.shared.exception.EntityDoesntBelongException;
import com.omar.hotel_reservation.shared.mapper.ReservationMapper;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReservationServiceTest {

    private static final AuthenticatedUser USER = new AuthenticatedUser(UUID.randomUUID(), "Ana", "Silva", "ana@example.com", Set.of());

    private static final AuthenticatedUser ANOTHER_USER = new AuthenticatedUser(UUID.randomUUID(), "Bia", "Souza", "bia@example.com", Set.of());

    private static final AuthenticatedUser ADMIN = new AuthenticatedUser(UUID.randomUUID(), "Admin", "Hotel", "admin@example.com",
            Set.of("reservation:read-all", "reservation:cancel-all"));

    private static final LocalDate CHECK_IN = LocalDate.now().plusDays(10);

    @InjectMocks
    private ReservationService reservationService;

    @Mock
    private ReservationRepository repository;

    @Mock
    private HotelClient hotelClient;

    @Mock
    private RoomClient roomClient;

    @Mock
    private ConfirmReservationProducer confirmReservationProducer;

    @Mock
    private CancelReservationProducer cancelReservationProducer;

    @Mock
    private ExpireReservationProducer expireReservationProducer;

    @Spy
    private ReservationMapper mapper;

    @BeforeEach
    void setup(){
        ReflectionTestUtils.setField(reservationService, "expiration", Duration.ofMinutes(30));
        lenient().when(hotelClient.findHotelById(1L)).thenReturn(Optional.of(createHotel()));
        lenient().when(repository.saveAndFlush(any(Reservation.class))).then(returnsFirstArg());
        lenient().when(repository.cancel(eq(1L), any())).thenReturn(1);
    }

    @Test
    @DisplayName("findByUserId asks for the hotels and rooms in groups, no matter how many reservations there are")
    void findByUserId_SearchesInGroups_WhenThereAreManyReservations() {
        List<Reservation> reservations = LongStream.rangeClosed(1, 150)
                .mapToObj(roomId -> Reservation.builder().id(roomId).hotelId(1L).roomId(roomId).status(Status.CONFIRMED).build()).toList();
        when(repository.findAllByUserId(USER.id())).thenReturn(reservations);
        when(hotelClient.findHotelsByIds(List.of(1L))).thenReturn(List.of(createHotel()));
        when(roomClient.findRoomsByIds(anyList())).thenAnswer(invocation -> invocation.<List<Long>>getArgument(0).stream()
                .map(id -> new RoomResponseDTO(id, 101, 1L, 2, RoomType.DOUBLE, RoomStatus.AVAILABLE, null, "BRL")).toList());

        assertThat(reservationService.findByUserId(USER.id())).hasSize(150)
                .allSatisfy(reservation -> assertThat(reservation.room().id()).isEqualTo(reservation.roomId()));

        verify(hotelClient, times(1)).findHotelsByIds(anyList());
        verify(roomClient, times(2)).findRoomsByIds(anyList());
        verifyNoMoreInteractions(hotelClient, roomClient);
    }

    @Test
    @DisplayName("findByUserId doesn't call the other services when there are no reservations")
    void findByUserId_ReturnsEmpty_WhenThereAreNoReservations() {
        when(repository.findAllByUserId(USER.id())).thenReturn(List.of());

        assertThat(reservationService.findByUserId(USER.id())).isEmpty();
        verifyNoInteractions(hotelClient, roomClient);
    }

    @Test
    @DisplayName("findByUserId throws EntityNotFoundException when the room of a reservation doesn't exist")
    void findByUserId_ThrowsEntityNotFoundException_WhenRoomDoesntExist() {
        UUID userId = USER.id();
        when(repository.findAllByUserId(USER.id())).thenReturn(List.of(Reservation.builder().id(1L).hotelId(1L).roomId(9L).status(Status.PENDING).build()));
        when(hotelClient.findHotelsByIds(List.of(1L))).thenReturn(List.of(createHotel()));
        when(roomClient.findRoomsByIds(List.of(9L))).thenReturn(List.of());

        assertThatExceptionOfType(EntityNotFoundException.class).isThrownBy(() -> reservationService.findByUserId(userId));
    }

    @Test
    @DisplayName("createReservation saves a pending reservation with the total of the period")
    void createReservation_CalculatesTotal_WhenRoomIsAvailable() {
        mockRoom(1L, RoomStatus.AVAILABLE);

        ReservationResponseDTO reservation = reservationService.createReservation(createRequest(), USER);

        assertThat(reservation.status()).isEqualTo(Status.PENDING);
        assertThat(reservation.totalAmount()).isEqualByComparingTo("351.00");
        assertThat(reservation.currency()).isEqualTo("BRL");
    }

    @Test
    @DisplayName("createReservation throws BusinessException when room is under maintenance")
    void createReservation_ThrowsBusinessException_WhenRoomIsUnderMaintenance() {
        mockRoom(1L, RoomStatus.MAINTENANCE);
        ReservationRequestDTO request = createRequest();

        assertThatExceptionOfType(BusinessException.class)
                .isThrownBy(() -> reservationService.createReservation(request, USER));
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("createReservation throws BusinessException and doesn't notify when room is reserved in the period")
    void createReservation_ThrowsBusinessException_WhenRoomIsReservedInThePeriod() {
        mockRoom(1L, RoomStatus.AVAILABLE);
        when(repository.existsInPeriod(null, 1L, CHECK_IN, CHECK_IN.plusDays(2))).thenReturn(true);
        ReservationRequestDTO request = createRequest();

        assertThatExceptionOfType(BusinessException.class)
                .isThrownBy(() -> reservationService.createReservation(request, USER));

        verify(repository, never()).saveAndFlush(any());
        verifyNoInteractions(confirmReservationProducer);
    }

    @Test
    @DisplayName("createReservation throws EntityDoesntBelongException when room belongs to another hotel")
    void createReservation_ThrowsEntityDoesntBelongException_WhenRoomBelongsToAnotherHotel() {
        mockRoom(2L, RoomStatus.AVAILABLE);
        ReservationRequestDTO request = createRequest();

        assertThatExceptionOfType(EntityDoesntBelongException.class)
                .isThrownBy(() -> reservationService.createReservation(request, USER));
    }

    @Test
    @DisplayName("cancelReservation cancels the reservation and notifies the guest")
    void cancelReservation_CancelsReservation_WhenReservationHasNotStarted() {
        mockRoom(1L, RoomStatus.AVAILABLE);
        Reservation reservation = createReservation(CHECK_IN);
        when(repository.findById(1L)).thenReturn(Optional.of(reservation));

        reservationService.cancelReservation(1L, USER);

        verify(repository).cancel(eq(1L), any());
        verify(cancelReservationProducer).sendCancelReservationTopic(any());
    }

    @Test
    @DisplayName("cancelReservation throws BusinessException when check in is today")
    void cancelReservation_ThrowsBusinessException_WhenReservationHasStarted() {
        when(repository.findById(1L)).thenReturn(Optional.of(createReservation(LocalDate.now())));

        assertThatExceptionOfType(BusinessException.class)
                .isThrownBy(() -> reservationService.cancelReservation(1L, USER));
    }

    @Test
    @DisplayName("cancelReservation throws BusinessException when reservation is already cancelled")
    void cancelReservation_ThrowsBusinessException_WhenReservationIsCancelled() {
        when(repository.findById(1L)).thenReturn(Optional.of(createReservation(CHECK_IN)));
        when(repository.cancel(eq(1L), any())).thenReturn(0);

        assertThatExceptionOfType(BusinessException.class)
                .isThrownBy(() -> reservationService.cancelReservation(1L, USER));

        verifyNoInteractions(cancelReservationProducer);
    }

    @Test
    @DisplayName("cancelReservation throws EntityNotFoundException when reservation belongs to another user")
    void cancelReservation_ThrowsEntityNotFoundException_WhenReservationBelongsToAnotherUser() {
        when(repository.findById(1L)).thenReturn(Optional.of(createReservation(CHECK_IN)));

        assertThatExceptionOfType(EntityNotFoundException.class)
                .isThrownBy(() -> reservationService.cancelReservation(1L, ANOTHER_USER));

        verify(repository, never()).cancel(any(), any());
    }

    @Test
    @DisplayName("cancelReservation notifies the guest when who cancels is an ADMIN")
    void cancelReservation_NotifiesGuest_WhenUserIsAdmin() {
        mockRoom(1L, RoomStatus.AVAILABLE);
        when(repository.findById(1L)).thenReturn(Optional.of(createReservation(CHECK_IN)));

        reservationService.cancelReservation(1L, ADMIN);

        verify(cancelReservationProducer).sendCancelReservationTopic(argThat(message -> message.email().equals(USER.email())));
    }

    private void mockRoom(Long hotelId, RoomStatus status){
        when(roomClient.findRoomById(1L)).thenReturn(Optional.of(
                new RoomResponseDTO(1L, 101, hotelId, 2, RoomType.DOUBLE, status, new BigDecimal("175.50"), "BRL")));
    }

    private ReservationRequestDTO createRequest(){
        return new ReservationRequestDTO(1L, 1L, CHECK_IN, CHECK_IN.plusDays(2));
    }

    private Reservation createReservation(LocalDate checkIn){
        return Reservation.builder().id(1L).hotelId(1L).roomId(1L).userId(USER.id()).guestEmail(USER.email()).checkInDate(checkIn)
                .checkOutDate(checkIn.plusDays(2)).status(Status.PENDING).build();
    }

    private HotelResponseDTO createHotel(){
        return new HotelResponseDTO(1L, "Hotel", null, null, "Brasil", "GO", "Goiania", null, HotelStatus.ACTIVE, HotelCategory.FIVE_STAR);
    }
}
