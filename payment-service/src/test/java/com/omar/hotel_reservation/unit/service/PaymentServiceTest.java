package com.omar.hotel_reservation.unit.service;

import com.omar.hotel_reservation.clients.HotelClient;
import com.omar.hotel_reservation.clients.ReservationClient;
import com.omar.hotel_reservation.clients.RoomClient;
import com.omar.hotel_reservation.dtos.request.PaymentRequestDTO;
import com.omar.hotel_reservation.dtos.request.RefundRequestDTO;
import com.omar.hotel_reservation.dtos.request.ReservationRequestDTO;
import com.omar.hotel_reservation.dtos.request.RoomRequestDTO;
import com.omar.hotel_reservation.dtos.response.*;
import com.omar.hotel_reservation.entities.Payment;
import com.omar.hotel_reservation.entities.PaymentMethod;
import com.omar.hotel_reservation.entities.PaymentStatus;
import com.omar.hotel_reservation.exceptions.BusinessException;
import com.omar.hotel_reservation.infra.security.AuthenticatedUser;
import com.omar.hotel_reservation.kafka.PaymentConfirmationProducer;
import com.omar.hotel_reservation.kafka.PaymentRefundProducer;
import com.omar.hotel_reservation.mappers.PaymentMapper;
import com.omar.hotel_reservation.repositories.PaymentRepository;
import com.omar.hotel_reservation.services.PaymentService;
import com.omar.hotel_reservation.utils.*;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    private static final AuthenticatedUser USER = new AuthenticatedUser(UUID.randomUUID(), "Ana", "Silva", "ana@example.com", false);

    private static final AuthenticatedUser ANOTHER_USER = new AuthenticatedUser(UUID.randomUUID(), "Bia", "Souza", "bia@example.com", false);

    @InjectMocks
    private PaymentService paymentService;

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private ReservationClient reservationClient;

    @Mock
    private RoomClient roomClient;

    @Mock
    private HotelClient hotelClient;

    @Mock
    private PaymentConfirmationProducer paymentConfirmationProducer;

    @Mock
    private PaymentRefundProducer paymentRefundProducer;

    @Spy
    private PaymentMapper mapper;

    @BeforeEach
    void setup(){
        lenient().when(hotelClient.findHotelById(1L)).thenReturn(Optional.of(new HotelResponseDTO(1L, "Hotel", null,
                null, "Brasil", "GO", "Goiania", null, HotelStatus.ACTIVE, HotelCategory.FIVE_STAR)));
        lenient().when(roomClient.findRoomById(1L)).thenReturn(Optional.of(
                new RoomResponseDTO(1L, 101, 1L, 2, RoomType.DOUBLE, RoomStatus.RESERVED)));
        lenient().when(paymentRepository.saveAndFlush(any(Payment.class))).then(returnsFirstArg());
        lenient().when(paymentRepository.refund(eq(1L), any())).thenReturn(1);
    }

    @Test
    @DisplayName("reservationPayment confirms the reservation and occupies the room")
    void reservationPayment_ConfirmsReservation_WhenReservationIsPending() {
        mockReservation(ReservationStatus.PENDING);

        assertThat(paymentService.reservationPayment(createRequest(), USER).status()).isEqualTo(PaymentStatus.COMPLETED);
        verify(reservationClient).updateReservation(argThat((ReservationRequestDTO reservation) ->
                reservation.status() == ReservationStatus.CONFIRMED));
        verify(roomClient).updateRoom(argThat((RoomRequestDTO room) -> room.status() == RoomStatus.OCCUPIED));
    }

    @Test
    @DisplayName("reservationPayment throws BusinessException when reservation is not pending")
    void reservationPayment_ThrowsBusinessException_WhenReservationIsNotPending() {
        mockReservation(ReservationStatus.CONFIRMED);

        assertThatExceptionOfType(BusinessException.class)
                .isThrownBy(() -> paymentService.reservationPayment(createRequest(), USER));
        verify(paymentRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("reservationPayment throws BusinessException when reservation has no total")
    void reservationPayment_ThrowsBusinessException_WhenReservationHasNoTotal() {
        mockReservation(ReservationStatus.PENDING, LocalDate.now().plusDays(10), null);

        assertThatExceptionOfType(BusinessException.class)
                .isThrownBy(() -> paymentService.reservationPayment(createRequest(), USER));
        verify(paymentRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("refundPayment refunds the payment and cancels the reservation")
    void refundPayment_CancelsReservation_WhenPaymentBelongsToReservation() {
        when(paymentRepository.findById(1L)).thenReturn(Optional.of(createPayment(1L)));
        mockReservation(ReservationStatus.CONFIRMED);

        paymentService.refundPayment(new RefundRequestDTO(1L, 1L), USER);

        verify(paymentRepository).refund(eq(1L), any());
        verify(reservationClient).updateReservation(argThat((ReservationRequestDTO reservation) ->
                reservation.status() == ReservationStatus.CANCELLED));
    }

    @Test
    @DisplayName("refundPayment throws BusinessException when payment belongs to another reservation")
    void refundPayment_ThrowsBusinessException_WhenPaymentBelongsToAnotherReservation() {
        when(paymentRepository.findById(1L)).thenReturn(Optional.of(createPayment(2L)));
        mockReservation(ReservationStatus.CONFIRMED);

        assertThatExceptionOfType(BusinessException.class)
                .isThrownBy(() -> paymentService.refundPayment(new RefundRequestDTO(1L, 1L), USER));
    }

    @Test
    @DisplayName("reservationPayment throws EntityNotFoundException when reservation belongs to another user")
    void reservationPayment_ThrowsEntityNotFoundException_WhenReservationBelongsToAnotherUser() {
        mockReservation(ReservationStatus.PENDING);

        assertThatExceptionOfType(EntityNotFoundException.class)
                .isThrownBy(() -> paymentService.reservationPayment(createRequest(), ANOTHER_USER));

        verify(paymentRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("refundPayment throws EntityNotFoundException when payment belongs to another user")
    void refundPayment_ThrowsEntityNotFoundException_WhenPaymentBelongsToAnotherUser() {
        when(paymentRepository.findById(1L)).thenReturn(Optional.of(createPayment(1L)));

        assertThatExceptionOfType(EntityNotFoundException.class)
                .isThrownBy(() -> paymentService.refundPayment(new RefundRequestDTO(1L, 1L), ANOTHER_USER));
    }

    @Test
    @DisplayName("refundPayment throws BusinessException and keeps the room when payment is already refunded")
    void refundPayment_ThrowsBusinessException_WhenPaymentIsRefunded() {
        when(paymentRepository.findById(1L)).thenReturn(Optional.of(createPayment(1L)));
        when(paymentRepository.refund(eq(1L), any())).thenReturn(0);
        mockReservation(ReservationStatus.CANCELLED);

        assertThatExceptionOfType(BusinessException.class)
                .isThrownBy(() -> paymentService.refundPayment(new RefundRequestDTO(1L, 1L), USER));

        verify(roomClient, never()).updateRoom(any());
    }

    @Test
    @DisplayName("refundPayment refunds and keeps the room when reservation was already cancelled")
    void refundPayment_KeepsRoom_WhenReservationIsCancelled() {
        when(paymentRepository.findById(1L)).thenReturn(Optional.of(createPayment(1L)));
        mockReservation(ReservationStatus.CANCELLED);

        paymentService.refundPayment(new RefundRequestDTO(1L, 1L), USER);

        verify(paymentRepository).refund(eq(1L), any());
        verify(roomClient, never()).updateRoom(any());
    }

    @Test
    @DisplayName("refundPayment throws BusinessException and keeps the room when the stay has already started")
    void refundPayment_ThrowsBusinessException_WhenStayHasStarted() {
        when(paymentRepository.findById(1L)).thenReturn(Optional.of(createPayment(1L)));
        mockReservation(ReservationStatus.CONFIRMED, LocalDate.now());

        assertThatExceptionOfType(BusinessException.class)
                .isThrownBy(() -> paymentService.refundPayment(new RefundRequestDTO(1L, 1L), USER));

        verify(roomClient, never()).updateRoom(any());
    }

    private void mockReservation(ReservationStatus status){
        mockReservation(status, LocalDate.now().plusDays(10));
    }

    private void mockReservation(ReservationStatus status, LocalDate checkIn){
        mockReservation(status, checkIn, new BigDecimal("351.00"));
    }

    private void mockReservation(ReservationStatus status, LocalDate checkIn, BigDecimal total){
        when(reservationClient.findReservationById(1L)).thenReturn(Optional.of(
                new ReservationResponseDTO(1L, 1L, 1L, USER.id(), checkIn, checkIn.plusDays(2), null, null, status,
                        total, "BRL", new GuestResponseDTO("Ana", "Silva", "ana@example.com"))));
    }

    private PaymentRequestDTO createRequest(){
        return new PaymentRequestDTO(1L, PaymentMethod.CREDIT_CARD);
    }

    private Payment createPayment(Long reservationId){
        return Payment.builder().id(1L).reservationId(reservationId).userId(USER.id()).status(PaymentStatus.COMPLETED).build();
    }
}
