package com.omar.hotel_reservation.messaging.payment;

import com.omar.hotel_reservation.domain.service.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Log4j2
public class PaymentRefusedConsumer {

    private final PaymentService paymentService;

    @KafkaListener(topics = "payment-refused-topic")
    public void consumePaymentRefused(PaymentKafka paymentKafka){
        log.info("Consuming records from topic: payment-refused-topic");
        paymentService.refundRefusedPayment(paymentKafka);
    }
}
