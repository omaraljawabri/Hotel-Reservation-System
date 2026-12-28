package com.omar.hotel_reservation.messaging.payment;

import com.omar.hotel_reservation.domain.service.OutboxService;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Log4j2
public class PaymentRefusedProducer {

    private final OutboxService outboxService;

    public void sendPaymentRefused(PaymentKafka paymentKafka){
        log.info("Sending payment refused topic");
        outboxService.enqueue("payment-refused-topic", paymentKafka.reservationId(), paymentKafka);
    }
}
