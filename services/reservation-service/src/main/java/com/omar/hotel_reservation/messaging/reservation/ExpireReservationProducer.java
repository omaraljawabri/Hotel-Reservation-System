package com.omar.hotel_reservation.messaging.reservation;

import com.omar.hotel_reservation.domain.service.OutboxService;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Log4j2
public class ExpireReservationProducer {

    private final OutboxService outboxService;

    public void sendExpireReservationTopic(ReservationKafka reservationKafka){
        log.info("Sending expire reservation topic");
        outboxService.enqueue("expire-reservation-topic", reservationKafka.reservationId(), reservationKafka);
    }
}
