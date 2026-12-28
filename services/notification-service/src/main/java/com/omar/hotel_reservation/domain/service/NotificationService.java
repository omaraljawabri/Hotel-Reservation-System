package com.omar.hotel_reservation.domain.service;

import com.omar.hotel_reservation.messaging.payment.PaymentKafka;
import com.omar.hotel_reservation.messaging.reservation.ReservationKafka;
import com.omar.hotel_reservation.persistence.entity.Notification;
import com.omar.hotel_reservation.persistence.repository.NotificationRepository;
import com.omar.hotel_reservation.shared.enums.NotificationType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository repository;

    public boolean isAlreadySent(String eventId){
        return eventId != null && repository.existsByEventId(eventId);
    }

    public void saveNotification(String eventId, NotificationType type, LocalDateTime sentAt, ReservationKafka reservationKafka){
        repository.save(
                Notification.builder()
                        .eventId(eventId)
                        .type(type)
                        .sentAt(sentAt)
                        .reservationKafka(reservationKafka)
                        .build()
        );
    }

    public void saveNotification(String eventId, NotificationType type, LocalDateTime sentAt, PaymentKafka paymentKafka){
        repository.save(
                Notification.builder()
                        .eventId(eventId)
                        .type(type)
                        .sentAt(sentAt)
                        .paymentKafka(paymentKafka)
                        .build()
        );
    }
}
