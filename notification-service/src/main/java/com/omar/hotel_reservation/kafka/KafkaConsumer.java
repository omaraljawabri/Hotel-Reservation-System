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
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Log4j2
public class KafkaConsumer {

    private final EmailService emailService;
    private final NotificationService notificationService;

    @KafkaListener(topics = "confirm-reservation-topic")
    public void consumeConfirmReservation(ReservationKafka reservationKafka) throws MessagingException {
        log.info("Consuming records from topic: confirm-reservation-topic");
        emailService.sendReservationEmail(reservationKafka, "confirm-reservation", "Confirm reservation");
        notificationService.sendEmail(NotificationType.CONFIRM_RESERVATION, LocalDateTime.now(), reservationKafka);
    }

    @KafkaListener(topics = "cancel-reservation-topic")
    public void consumeCancelReservation(ReservationKafka reservationKafka) throws MessagingException {
        log.info("Consuming records from topic: cancel-reservation-topic");
        emailService.sendReservationEmail(reservationKafka, "cancel-reservation", "Cancel reservation");
        notificationService.sendEmail(NotificationType.CANCEL_RESERVATION, LocalDateTime.now(), reservationKafka);
    }

    @KafkaListener(topics = "payment-confirmation-topic")
    public void consumePaymentConfirmation(PaymentKafka paymentKafka) throws MessagingException {
        log.info("Consuming records from topic: payment-confirmation-topic");
        emailService.sendPaymentEmail(paymentKafka, "payment-confirmation", "Payment confirmation");
        notificationService.sendEmail(NotificationType.CONFIRM_PAYMENT, LocalDateTime.now(), paymentKafka);
    }

    @KafkaListener(topics = "payment-refund-topic")
    public void consumePaymentRefund(PaymentKafka paymentKafka) throws MessagingException {
        log.info("Consuming records from topic: payment-refund-topic");
        emailService.sendPaymentEmail(paymentKafka, "payment-refund", "Payment refund");
        notificationService.sendEmail(NotificationType.REFUND_PAYMENT, LocalDateTime.now(), paymentKafka);
    }
}
