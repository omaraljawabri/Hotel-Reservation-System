package com.omar.hotel_reservation.messaging.payment;

import com.omar.hotel_reservation.domain.service.OutboxService;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Log4j2
public class PaymentConfirmationProducer {

    private final OutboxService outboxService;

    public void sendPaymentConfirmation(PaymentKafka paymentKafka){
        log.info("Sending payment confirmation");
        outboxService.enqueue("payment-confirmation-topic", paymentKafka.reservationId(), paymentKafka);
    }
}
