package com.omar.hotel_reservation.unit.service;

import com.omar.hotel_reservation.clients.HotelClient;
import com.omar.hotel_reservation.clients.ReservationClient;
import com.omar.hotel_reservation.clients.RoomClient;
import com.omar.hotel_reservation.clients.UserClient;
import com.omar.hotel_reservation.dtos.request.PaymentRequestDTO;
import com.omar.hotel_reservation.dtos.request.RefundRequestDTO;
import com.omar.hotel_reservation.dtos.request.ReservationRequestDTO;
import com.omar.hotel_reservation.dtos.request.RoomRequestDTO;
import com.omar.hotel_reservation.dtos.response.*;
import com.omar.hotel_reservation.entities.Payment;
import com.omar.hotel_reservation.entities.PaymentMethod;
import com.omar.hotel_reservation.entities.PaymentStatus;
import com.omar.hotel_reservation.exceptions.BusinessException;
import com.omar.hotel_reservation.kafka.PaymentConfirmationProducer;
import com.omar.hotel_reservation.kafka.PaymentRefundProducer;
import com.omar.hotel_reservation.mappers.PaymentMapper;
import com.omar.hotel_reservation.repositories.PaymentRepository;
import com.omar.hotel_reservation.services.PaymentService;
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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @InjectMocks
    private PaymentService paymentService;

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private ReservationClient reservationClient;

    @Mock
    private RoomClient roomClient;

    @Mock
    private UserClient userClient;

    @Mock
    private HotelClient hotelClient;

    @Mock
    private SystemTokenService systemTokenService;

    @Mock
    private PaymentConfirmationProducer paymentConfirmationProducer;

    @Mock
    private PaymentRefundProducer paymentRefundProducer;

    @Spy
    private PaymentMapper mapper;

    @BeforeEach
    void setup(){
        lenient().when(userClient.findUserById(eq(1L), any())).thenReturn(Optional.of(
                new UserResponseDTO(1L, "Ana", "Silva", "ana@example.com", UserRole.USER, true)));
        lenient().when(hotelClient.findHotelById(eq(1L), any())).thenReturn(Optional.of(new HotelResponseDTO(1L, "Hotel", null,
                null, "Brasil", "GO", "Goiania", null, HotelStatus.ACTIVE, HotelCategory.FIVE_STAR)));
        lenient().when(roomClient.findRoomById(eq(1L), any())).thenReturn(Optional.of(
                new RoomResponseDTO(1L, 101, 1L, 2, RoomType.DOUBLE, RoomStatus.RESERVED)));
        lenient().when(paymentRepository.save(any(Payment.class))).then(returnsFirstArg());
    }

    @Test
    @DisplayName("reservationPayment confirms the reservation and occupies the room")
    void reservationPayment_ConfirmsReservation_WhenReservationIsPending() {
        mockReservation(ReservationStatus.PENDING);

        assertThat(paymentService.reservationPayment(createRequest()).status()).isEqualTo(PaymentStatus.COMPLETED);
        verify(reservationClient).updateReservation(argThat((ReservationRequestDTO reservation) ->
                reservation.status() == ReservationStatus.CONFIRMED), any());
        verify(roomClient).updateRoom(argThat((RoomRequestDTO room) -> room.status() == RoomStatus.OCCUPIED), any());
    }

    @Test
    @DisplayName("reservationPayment throws BusinessException when reservation is not pending")
    void reservationPayment_ThrowsBusinessException_WhenReservationIsNotPending() {
        mockReservation(ReservationStatus.CONFIRMED);

        assertThatExceptionOfType(BusinessException.class)
                .isThrownBy(() -> paymentService.reservationPayment(createRequest()));
        verify(paymentRepository, never()).save(any());
    }

    @Test
    @DisplayName("refundPayment refunds the payment and cancels the reservation")
    void refundPayment_CancelsReservation_WhenPaymentBelongsToReservation() {
        Payment payment = createPayment(1L);
        when(paymentRepository.findById(1L)).thenReturn(Optional.of(payment));
        mockReservation(ReservationStatus.CONFIRMED);

        paymentService.refundPayment(new RefundRequestDTO(1L, 1L));

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        verify(reservationClient).updateReservation(argThat((ReservationRequestDTO reservation) ->
                reservation.status() == ReservationStatus.CANCELLED), any());
    }

    @Test
    @DisplayName("refundPayment throws BusinessException when payment belongs to another reservation")
    void refundPayment_ThrowsBusinessException_WhenPaymentBelongsToAnotherReservation() {
        when(paymentRepository.findById(1L)).thenReturn(Optional.of(createPayment(2L)));
        mockReservation(ReservationStatus.CONFIRMED);

        assertThatExceptionOfType(BusinessException.class)
                .isThrownBy(() -> paymentService.refundPayment(new RefundRequestDTO(1L, 1L)));
    }

    private void mockReservation(ReservationStatus status){
        LocalDate checkIn = LocalDate.now().plusDays(10);
        when(reservationClient.findReservationById(eq(1L), any())).thenReturn(Optional.of(
                new ReservationResponseDTO(1L, 1L, 1L, 1L, checkIn, checkIn.plusDays(2), null, null, status)));
    }

    private PaymentRequestDTO createRequest(){
        return new PaymentRequestDTO(1L, new BigDecimal("350.00"), "BRL", PaymentMethod.CREDIT_CARD);
    }

    private Payment createPayment(Long reservationId){
        return Payment.builder().id(1L).reservationId(reservationId).userId(1L).status(PaymentStatus.COMPLETED).build();
    }
}
