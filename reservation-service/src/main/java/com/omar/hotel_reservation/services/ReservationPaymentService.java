package com.omar.hotel_reservation.services;

import com.omar.hotel_reservation.entities.Reservation;
import com.omar.hotel_reservation.entities.Status;
import com.omar.hotel_reservation.kafka.PaymentKafka;
import com.omar.hotel_reservation.kafka.PaymentRefusedProducer;
import com.omar.hotel_reservation.repositories.ReservationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;

// The same event can arrive more than once, so the state of the reservation tells if there is something to do
@Service
@RequiredArgsConstructor
@Log4j2
public class ReservationPaymentService {

    private final ReservationRepository repository;
    private final PaymentRefusedProducer paymentRefusedProducer;

    // The reservation may have been cancelled or changed after the payment read it. In this case, the payment is refunded
    @Transactional
    public void confirmReservation(PaymentKafka paymentKafka) {
        Optional<Reservation> reservation = repository.findWithLockById(paymentKafka.reservationId());
        if (reservation.filter(found -> isPaidBy(found, paymentKafka)).isPresent()) {
            return;
        }
        if (reservation.filter(found -> canBePaidBy(found, paymentKafka)).isEmpty()) {
            log.warn("WARNING - Payment {} refused, reservation {} can't be confirmed", paymentKafka.paymentId(), paymentKafka.reservationId());
            paymentRefusedProducer.sendPaymentRefused(paymentKafka);
            return;
        }
        reservation.get().setStatus(Status.CONFIRMED);
        reservation.get().setPaymentId(paymentKafka.paymentId());
    }

    // A refund of a refused payment doesn't cancel the reservation, which was never confirmed by it
    @Transactional
    public void cancelReservation(PaymentKafka paymentKafka) {
        repository.findWithLockById(paymentKafka.reservationId())
                .filter(reservation -> reservation.getStatus() == Status.CONFIRMED)
                .filter(reservation -> reservation.getPaymentId() == null || reservation.getPaymentId().equals(paymentKafka.paymentId()))
                .ifPresent(reservation -> repository.cancel(reservation.getId(), LocalDateTime.now()));
    }

    private boolean isPaidBy(Reservation reservation, PaymentKafka paymentKafka){
        return reservation.getStatus() == Status.CONFIRMED && paymentKafka.paymentId().equals(reservation.getPaymentId());
    }

    // An ADMIN can confirm the reservation before the payment arrives
    private boolean canBePaidBy(Reservation reservation, PaymentKafka paymentKafka){
        return reservation.getStatus() != Status.CANCELLED && reservation.getPaymentId() == null
                && reservation.getTotalAmount() != null && reservation.getTotalAmount().compareTo(paymentKafka.amount()) == 0
                && reservation.getCurrency().equals(paymentKafka.currency());
    }
}
