package com.omar.hotel_reservation.services;

import com.omar.hotel_reservation.entities.DiscardedPayment;
import com.omar.hotel_reservation.entities.Reservation;
import com.omar.hotel_reservation.entities.Status;
import com.omar.hotel_reservation.kafka.PaymentKafka;
import com.omar.hotel_reservation.kafka.PaymentRefusedProducer;
import com.omar.hotel_reservation.repositories.DiscardedPaymentRepository;
import com.omar.hotel_reservation.repositories.ReservationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;

// The same event can arrive more than once, and a refund can arrive before the confirmation of the same payment
@Service
@RequiredArgsConstructor
@Log4j2
public class ReservationPaymentService {

    private final ReservationRepository repository;
    private final DiscardedPaymentRepository discardedPaymentRepository;
    private final PaymentRefusedProducer paymentRefusedProducer;

    // The reservation may have been cancelled or changed after the payment read it. In this case, the payment is refunded
    @Transactional
    public void confirmReservation(PaymentKafka paymentKafka) {
        Optional<Reservation> reservation = repository.findWithLockById(paymentKafka.reservationId());
        if (isDiscarded(paymentKafka) || reservation.filter(found -> isPaidBy(found, paymentKafka)).isPresent()) {
            return;
        }
        if (reservation.filter(found -> canBePaidBy(found, paymentKafka)).isEmpty()) {
            log.warn("WARNING - Payment {} refused, reservation {} can't be confirmed", paymentKafka.paymentId(), paymentKafka.reservationId());
            discard(paymentKafka);
            paymentRefusedProducer.sendPaymentRefused(paymentKafka);
            return;
        }
        reservation.get().setStatus(Status.CONFIRMED);
        reservation.get().setPaymentId(paymentKafka.paymentId());
    }

    // The refund of a refused payment doesn't cancel the reservation, which was never confirmed by it.
    // Reservations confirmed before the payments were made by events have no payment id
    @Transactional
    public void cancelReservation(PaymentKafka paymentKafka) {
        Optional<Reservation> reservation = repository.findWithLockById(paymentKafka.reservationId());
        if (isDiscarded(paymentKafka)) {
            return;
        }
        discard(paymentKafka);
        reservation.filter(found -> found.getPaymentId() == null || isPaidBy(found, paymentKafka))
                .ifPresent(found -> repository.cancel(found.getId(), LocalDateTime.now()));
    }

    private boolean isDiscarded(PaymentKafka paymentKafka){
        return discardedPaymentRepository.existsById(paymentKafka.paymentId());
    }

    private void discard(PaymentKafka paymentKafka){
        discardedPaymentRepository.saveAndFlush(new DiscardedPayment(paymentKafka.paymentId(), paymentKafka.reservationId(), LocalDateTime.now()));
    }

    private boolean isPaidBy(Reservation reservation, PaymentKafka paymentKafka){
        return paymentKafka.paymentId().equals(reservation.getPaymentId());
    }

    // An ADMIN can confirm the reservation before the payment arrives
    private boolean canBePaidBy(Reservation reservation, PaymentKafka paymentKafka){
        return reservation.getStatus() != Status.CANCELLED && reservation.getPaymentId() == null
                && reservation.getTotalAmount() != null && reservation.getTotalAmount().compareTo(paymentKafka.amount()) == 0
                && reservation.getCurrency().equals(paymentKafka.currency());
    }
}
