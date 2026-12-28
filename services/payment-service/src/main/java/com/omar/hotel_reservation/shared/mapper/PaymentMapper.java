package com.omar.hotel_reservation.shared.mapper;

import com.omar.hotel_reservation.application.dto.request.PaymentRequestDTO;
import com.omar.hotel_reservation.application.dto.response.HotelResponseDTO;
import com.omar.hotel_reservation.application.dto.response.PaymentResponseDTO;
import com.omar.hotel_reservation.application.dto.response.ReservationResponseDTO;
import com.omar.hotel_reservation.application.dto.response.RoomResponseDTO;
import com.omar.hotel_reservation.messaging.payment.PaymentKafka;
import com.omar.hotel_reservation.persistence.entity.Payment;
import org.springframework.stereotype.Service;

@Service
public class PaymentMapper {

    public Payment toPayment(PaymentRequestDTO paymentRequestDTO, ReservationResponseDTO reservationResponseDTO){
        return Payment.builder()
                .reservationId(paymentRequestDTO.reservationId())
                .userId(reservationResponseDTO.userId())
                .amount(reservationResponseDTO.totalAmount())
                .currency(reservationResponseDTO.currency())
                .paymentMethod(paymentRequestDTO.paymentMethod())
                .build();
    }

    public PaymentResponseDTO toPaymentResponse(Payment payment, ReservationResponseDTO reservationResponseDTO, RoomResponseDTO roomResponseDTO){
        return new PaymentResponseDTO(
                payment.getId(),
                payment.getReservationId(),
                payment.getUserId(),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getPaymentDate(),
                payment.getPaymentMethod(),
                payment.getStatus(),
                reservationResponseDTO,
                roomResponseDTO
        );
    }

    public PaymentKafka toPaymentKafka(Payment payment, ReservationResponseDTO reservationResponseDTO, HotelResponseDTO hotelResponseDTO, RoomResponseDTO roomResponseDTO){
        return new PaymentKafka(
                payment.getId(),
                payment.getReservationId(),
                reservationResponseDTO.guest().firstName(),
                reservationResponseDTO.guest().lastName(),
                reservationResponseDTO.guest().email(),
                payment.getPaymentMethod(),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getPaymentDate(),
                hotelResponseDTO.name(),
                roomResponseDTO.roomNumber()
        );
    }
}
