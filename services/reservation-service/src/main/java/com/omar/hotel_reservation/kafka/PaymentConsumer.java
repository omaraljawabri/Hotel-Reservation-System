package com.omar.hotel_reservation.kafka;

import com.omar.hotel_reservation.services.ReservationPaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Log4j2
public class PaymentConsumer {

    private final ReservationPaymentService reservationPaymentService;

    @KafkaListener(topics = "payment-confirmation-topic")
    public void consumePaymentConfirmation(PaymentKafka paymentKafka){
        log.info("Consuming records from topic: payment-confirmation-topic");
        if (hasReservation(paymentKafka)) {
            reservationPaymentService.confirmReservation(paymentKafka);
        }
    }

    @KafkaListener(topics = "payment-refund-topic")
    public void consumePaymentRefund(PaymentKafka paymentKafka){
        log.info("Consuming records from topic: payment-refund-topic");
        if (hasReservation(paymentKafka)) {
            reservationPaymentService.cancelReservation(paymentKafka);
        }
    }

    // The messages sent by the previous version were only for the emails and don't have the reservation
    private boolean hasReservation(PaymentKafka paymentKafka){
        return paymentKafka.reservationId() != null && paymentKafka.paymentId() != null;
    }
}
