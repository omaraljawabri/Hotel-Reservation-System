package com.omar.hotel_reservation.services;

import com.omar.hotel_reservation.clients.HotelClient;
import com.omar.hotel_reservation.clients.ReservationClient;
import com.omar.hotel_reservation.clients.RoomClient;
import com.omar.hotel_reservation.dtos.request.PaymentRequestDTO;
import com.omar.hotel_reservation.dtos.request.RefundRequestDTO;
import com.omar.hotel_reservation.dtos.request.ReservationRequestDTO;
import com.omar.hotel_reservation.dtos.request.RoomRequestDTO;
import com.omar.hotel_reservation.dtos.response.*;
import com.omar.hotel_reservation.entities.Payment;
import com.omar.hotel_reservation.entities.PaymentStatus;
import com.omar.hotel_reservation.exceptions.BusinessException;
import com.omar.hotel_reservation.infra.security.AuthenticatedUser;
import com.omar.hotel_reservation.kafka.PaymentConfirmationProducer;
import com.omar.hotel_reservation.kafka.PaymentKafka;
import com.omar.hotel_reservation.kafka.PaymentRefundProducer;
import com.omar.hotel_reservation.mappers.PaymentMapper;
import com.omar.hotel_reservation.repositories.PaymentRepository;
import com.omar.hotel_reservation.utils.ReservationStatus;
import com.omar.hotel_reservation.utils.RoomStatus;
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

    private final PaymentRepository paymentRepository;
    private final ReservationClient reservationClient;
    private final RoomClient roomClient;
    private final HotelClient hotelClient;
    private final PaymentMapper mapper;
    private final PaymentConfirmationProducer paymentConfirmationProducer;
    private final PaymentRefundProducer paymentRefundProducer;

    @Transactional
    public PaymentResponseDTO reservationPayment(PaymentRequestDTO paymentRequestDTO, AuthenticatedUser user) {
        ReservationResponseDTO reservationResponseDTO = validateReservation(paymentRequestDTO.reservationId(), user);
        RoomResponseDTO roomResponseDTO = validateRoom(reservationResponseDTO.roomId());
        HotelResponseDTO hotelResponseDTO = validateHotel(roomResponseDTO.hotelId());
        if (reservationResponseDTO.status() != ReservationStatus.PENDING){
            throw new BusinessException(String.format("Reservation with id %d is not able to be payed", reservationResponseDTO.id()));
        }
        if (reservationResponseDTO.totalAmount() == null){
            throw new BusinessException(String.format("Reservation with id %d was made before the rooms had a price, make a new one", reservationResponseDTO.id()));
        }
        if (roomResponseDTO.status() != RoomStatus.RESERVED){
            throw new BusinessException(String.format("Room with id %d is not able to be payed", roomResponseDTO.id()));
        }
        Payment payment = mapper.toPayment(paymentRequestDTO, reservationResponseDTO);
        payment.setPaymentDate(LocalDateTime.now());
        payment.setStatus(PaymentStatus.COMPLETED);
        Payment paymentSaved = savePayment(payment);
        updateReservation(reservationResponseDTO, ReservationStatus.CONFIRMED);
        updateRoom(roomResponseDTO, RoomStatus.OCCUPIED);
        paymentConfirmationProducer.sendPaymentConfirmation(new PaymentKafka(
                reservationResponseDTO.guest().firstName(),
                reservationResponseDTO.guest().lastName(),
                reservationResponseDTO.guest().email(),
                payment.getPaymentMethod(),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getPaymentDate(),
                hotelResponseDTO.name(),
                roomResponseDTO.roomNumber()
        ));
        return mapper.toPaymentResponse(paymentSaved, reservationResponseDTO, roomResponseDTO);
    }

    @Transactional
    public void refundPayment(RefundRequestDTO refundRequestDTO, AuthenticatedUser user) {
        Payment payment = paymentRepository.findById(refundRequestDTO.paymentId())
                .filter(found -> user.canAccess(found.getUserId()))
                .orElseThrow(() -> new EntityNotFoundException(String.format("Payment with id: %d, not found", refundRequestDTO.paymentId())));
        ReservationResponseDTO reservationResponseDTO = validateReservation(refundRequestDTO.reservationId(), user);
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
        // A cancelled reservation has already released the room, which may belong to another guest by now
        if (!isCancelled){
            updateReservation(reservationResponseDTO, ReservationStatus.CANCELLED);
            updateRoom(roomResponseDTO, RoomStatus.AVAILABLE);
        }
        paymentRefundProducer.sendPaymentRefund(new PaymentKafka(
                reservationResponseDTO.guest().firstName(),
                reservationResponseDTO.guest().lastName(),
                reservationResponseDTO.guest().email(),
                payment.getPaymentMethod(),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getPaymentDate(),
                hotelResponseDTO.name(),
                roomResponseDTO.roomNumber()
        ));
    }

    // Written before the other services are called, so the unique index refuses a simultaneous payment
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

    private ReservationResponseDTO validateReservation(Long reservationId, AuthenticatedUser user){
        return reservationClient.findReservationById(reservationId)
                .filter(reservation -> user.canAccess(reservation.userId()))
                .orElseThrow(() -> new EntityNotFoundException(String.format("Reservation with id: %d, not found", reservationId)));
    }

    private void updateReservation(ReservationResponseDTO reservationResponseDTO, ReservationStatus status){
        reservationClient.updateReservation(new ReservationRequestDTO(
                reservationResponseDTO.id(),
                reservationResponseDTO.hotelId(),
                reservationResponseDTO.roomId(),
                reservationResponseDTO.checkInDate(),
                reservationResponseDTO.checkOutDate(),
                status
        ));
    }

    private void updateRoom(RoomResponseDTO roomResponseDTO, RoomStatus status) {
        roomClient.updateRoom(new RoomRequestDTO(
                roomResponseDTO.id(),
                roomResponseDTO.roomNumber(),
                roomResponseDTO.hotelId(),
                roomResponseDTO.capacity(),
                roomResponseDTO.type(),
                status
        ));
    }

}
