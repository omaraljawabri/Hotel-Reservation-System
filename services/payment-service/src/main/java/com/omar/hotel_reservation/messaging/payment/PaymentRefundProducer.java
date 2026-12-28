package com.omar.hotel_reservation.messaging.payment;

import com.omar.hotel_reservation.domain.service.OutboxService;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Log4j2
public class PaymentRefundProducer {

    private final OutboxService outboxService;

    public void sendPaymentRefund(PaymentKafka paymentKafka){
        log.info("Sending payment refund");
        outboxService.enqueue("payment-refund-topic", paymentKafka.reservationId(), paymentKafka);
    }
}
