package com.omar.hotel_reservation.services;

import com.omar.hotel_reservation.entities.Notification;
import com.omar.hotel_reservation.entities.NotificationType;
import com.omar.hotel_reservation.producers.payment.PaymentKafka;
import com.omar.hotel_reservation.producers.reservation.ReservationKafka;
import com.omar.hotel_reservation.repositories.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository repository;

    // Events sent by the previous version have no id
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
