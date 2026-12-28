package com.omar.hotel_reservation.persistence.entity;

import com.omar.hotel_reservation.entities.NotificationType;
import com.omar.hotel_reservation.producers.payment.PaymentKafka;
import com.omar.hotel_reservation.producers.reservation.ReservationKafka;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

@AllArgsConstructor
@NoArgsConstructor
@Data
@Builder
@Document
public class Notification {

    @Id
    private String id;
    @Indexed
    private String eventId;

    private NotificationType type;
    private LocalDateTime sentAt;
    private ReservationKafka reservationKafka;
    private PaymentKafka paymentKafka;
}
