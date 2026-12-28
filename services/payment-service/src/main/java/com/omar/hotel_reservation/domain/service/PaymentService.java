package com.omar.hotel_reservation.domain.service;

import com.omar.hotel_reservation.application.dto.request.PaymentRequestDTO;
import com.omar.hotel_reservation.application.dto.request.RefundRequestDTO;
import com.omar.hotel_reservation.application.dto.response.*;
import com.omar.hotel_reservation.client.hotel.HotelClient;
import com.omar.hotel_reservation.client.reservation.ReservationClient;
import com.omar.hotel_reservation.client.room.RoomClient;
import com.omar.hotel_reservation.configuration.security.AuthenticatedUser;
import com.omar.hotel_reservation.messaging.payment.PaymentConfirmationProducer;
import com.omar.hotel_reservation.messaging.payment.PaymentKafka;
import com.omar.hotel_reservation.messaging.payment.PaymentRefundProducer;
import com.omar.hotel_reservation.persistence.entity.Payment;
import com.omar.hotel_reservation.persistence.repository.PaymentRepository;
import com.omar.hotel_reservation.shared.enums.PaymentStatus;
import com.omar.hotel_reservation.shared.enums.ReservationStatus;
import com.omar.hotel_reservation.shared.exception.BusinessException;
import com.omar.hotel_reservation.shared.mapper.PaymentMapper;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class PaymentService {

    private static final String REFUND_ALL = "payment:refund-all";

    private final PaymentRepository paymentRepository;
    private final ReservationClient reservationClient;
    private final RoomClient roomClient;
    private final HotelClient hotelClient;
    private final PaymentMapper mapper;
    private final PaymentConfirmationProducer paymentConfirmationProducer;
    private final PaymentRefundProducer paymentRefundProducer;

    @Transactional
    public PaymentResponseDTO reservationPayment(PaymentRequestDTO paymentRequestDTO, AuthenticatedUser user) {
        ReservationResponseDTO reservationResponseDTO = validateReservation(paymentRequestDTO.reservationId(), user, "payment:create-all");
        RoomResponseDTO roomResponseDTO = validateRoom(reservationResponseDTO.roomId());
        HotelResponseDTO hotelResponseDTO = validateHotel(roomResponseDTO.hotelId());
        if (reservationResponseDTO.status() != ReservationStatus.PENDING){
            throw new BusinessException(String.format("Reservation with id %d is not able to be payed", reservationResponseDTO.id()));
        }
        if (reservationResponseDTO.totalAmount() == null){
            throw new BusinessException(String.format("Reservation with id %d was made before the rooms had a price, cancel it and make a new one", reservationResponseDTO.id()));
        }
        Payment payment = mapper.toPayment(paymentRequestDTO, reservationResponseDTO);
        payment.setPaymentDate(LocalDateTime.now());
        payment.setStatus(PaymentStatus.COMPLETED);
        Payment paymentSaved = savePayment(payment);
        paymentConfirmationProducer.sendPaymentConfirmation(mapper.toPaymentKafka(payment, reservationResponseDTO, hotelResponseDTO, roomResponseDTO));
        return mapper.toPaymentResponse(paymentSaved, reservationResponseDTO, roomResponseDTO);
    }

    @Transactional
    public void refundPayment(RefundRequestDTO refundRequestDTO, AuthenticatedUser user) {
        Payment payment = paymentRepository.findById(refundRequestDTO.paymentId())
                .filter(found -> user.canAccess(found.getUserId(), REFUND_ALL))
                .orElseThrow(() -> new EntityNotFoundException(String.format("Payment with id: %d, not found", refundRequestDTO.paymentId())));
        ReservationResponseDTO reservationResponseDTO = validateReservation(refundRequestDTO.reservationId(), user, REFUND_ALL);
        RoomResponseDTO roomResponseDTO = validateRoom(reservationResponseDTO.roomId());
        HotelResponseDTO hotelResponseDTO = validateHotel(roomResponseDTO.hotelId());
        if (!Objects.equals(payment.getReservationId(), refundRequestDTO.reservationId())){
            throw new BusinessException(String.format("Reservation with id %d doesn't belong to payment with id %d", refundRequestDTO.reservationId(), refundRequestDTO.paymentId()));
        }
        boolean isCancelled = reservationResponseDTO.status() == ReservationStatus.CANCELLED;
        if (!isCancelled && !reservationResponseDTO.checkInDate().isAfter(LocalDate.now())){
            throw new BusinessException("Your reservation time has already started, you can no longer refund the payment");
        }
        if (paymentRepository.refund(payment.getId(), LocalDateTime.now()) == 0){
            throw new BusinessException(String.format("Payment with id %d is not able to be refunded", payment.getId()));
        }
        paymentRefundProducer.sendPaymentRefund(mapper.toPaymentKafka(payment, reservationResponseDTO, hotelResponseDTO, roomResponseDTO));
    }

    @Transactional
    public void refundRefusedPayment(PaymentKafka paymentKafka) {
        if (paymentRepository.refund(paymentKafka.paymentId(), LocalDateTime.now()) == 1){
            paymentRefundProducer.sendPaymentRefund(paymentKafka);
        }
    }

    private Payment savePayment(Payment payment){
        try {
            return paymentRepository.saveAndFlush(payment);
        } catch (DataIntegrityViolationException exception) {
            throw new BusinessException(String.format("Reservation with id %d is already payed", payment.getReservationId()));
        }
    }

    private RoomResponseDTO validateRoom(Long roomId){
        return roomClient.findRoomById(roomId)
                .orElseThrow(() -> new EntityNotFoundException(String.format("Room with id: %d, not found", roomId)));
    }

    private HotelResponseDTO validateHotel(Long hotelId){
        return hotelClient.findHotelById(hotelId)
                .orElseThrow(() -> new EntityNotFoundException(String.format("Hotel with id: %d, not found", hotelId)));
    }

    private ReservationResponseDTO validateReservation(Long reservationId, AuthenticatedUser user, String permissionForAll){
        return reservationClient.findReservationById(reservationId)
                .filter(reservation -> user.canAccess(reservation.userId(), permissionForAll))
                .orElseThrow(() -> new EntityNotFoundException(String.format("Reservation with id: %d, not found", reservationId)));
    }
}
