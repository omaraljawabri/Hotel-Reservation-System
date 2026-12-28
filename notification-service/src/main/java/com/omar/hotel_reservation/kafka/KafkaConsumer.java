package com.omar.hotel_reservation.kafka;

import com.omar.hotel_reservation.entities.NotificationType;
import com.omar.hotel_reservation.producers.payment.PaymentKafka;
import com.omar.hotel_reservation.producers.reservation.ReservationKafka;
import com.omar.hotel_reservation.services.EmailService;
import com.omar.hotel_reservation.services.NotificationService;
import jakarta.mail.MessagingException;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Log4j2
public class KafkaConsumer {

    private static final String EVENT_ID = "eventId";

    private final EmailService emailService;
    private final NotificationService notificationService;

    @KafkaListener(topics = "confirm-reservation-topic")
    public void consumeConfirmReservation(@Header(name = EVENT_ID, required = false) String eventId, @Payload ReservationKafka reservationKafka) throws MessagingException {
        log.info("Consuming records from topic: confirm-reservation-topic");
        notifyReservation(eventId, NotificationType.CONFIRM_RESERVATION, reservationKafka, "confirm-reservation", "Confirm reservation");
    }

    @KafkaListener(topics = "cancel-reservation-topic")
    public void consumeCancelReservation(@Header(name = EVENT_ID, required = false) String eventId, @Payload ReservationKafka reservationKafka) throws MessagingException {
        log.info("Consuming records from topic: cancel-reservation-topic");
        notifyReservation(eventId, NotificationType.CANCEL_RESERVATION, reservationKafka, "cancel-reservation", "Cancel reservation");
    }

    @KafkaListener(topics = "expire-reservation-topic")
    public void consumeExpireReservation(@Header(name = EVENT_ID, required = false) String eventId, @Payload ReservationKafka reservationKafka) throws MessagingException {
        log.info("Consuming records from topic: expire-reservation-topic");
        notifyReservation(eventId, NotificationType.EXPIRE_RESERVATION, reservationKafka, "expire-reservation", "Reservation expired");
    }

    @KafkaListener(topics = "payment-confirmation-topic")
    public void consumePaymentConfirmation(@Header(name = EVENT_ID, required = false) String eventId, @Payload PaymentKafka paymentKafka) throws MessagingException {
        log.info("Consuming records from topic: payment-confirmation-topic");
        notifyPayment(eventId, NotificationType.CONFIRM_PAYMENT, paymentKafka, "payment-confirmation", "Payment confirmation");
    }

    @KafkaListener(topics = "payment-refund-topic")
    public void consumePaymentRefund(@Header(name = EVENT_ID, required = false) String eventId, @Payload PaymentKafka paymentKafka) throws MessagingException {
        log.info("Consuming records from topic: payment-refund-topic");
        notifyPayment(eventId, NotificationType.REFUND_PAYMENT, paymentKafka, "payment-refund", "Payment refund");
    }

    // Saved after the email is sent, so a failure makes the event be consumed again instead of losing the email
    private void notifyReservation(String eventId, NotificationType type, ReservationKafka reservationKafka, String templateName, String subject) throws MessagingException {
        if (notificationService.isAlreadySent(eventId)) {
            log.info("Event {} was already notified", eventId);
            return;
        }
        emailService.sendReservationEmail(reservationKafka, templateName, subject);
        notificationService.saveNotification(eventId, type, LocalDateTime.now(), reservationKafka);
    }

    private void notifyPayment(String eventId, NotificationType type, PaymentKafka paymentKafka, String templateName, String subject) throws MessagingException {
        if (notificationService.isAlreadySent(eventId)) {
            log.info("Event {} was already notified", eventId);
            return;
        }
        emailService.sendPaymentEmail(paymentKafka, templateName, subject);
        notificationService.saveNotification(eventId, type, LocalDateTime.now(), paymentKafka);
    }
}
