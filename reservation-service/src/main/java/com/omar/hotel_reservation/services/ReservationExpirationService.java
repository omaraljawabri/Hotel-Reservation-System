package com.omar.hotel_reservation.services;

import com.omar.hotel_reservation.repositories.ReservationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Log4j2
public class ReservationExpirationService {

    private static final Limit BATCH_SIZE = Limit.of(100);

    private final ReservationRepository repository;
    private final ReservationService reservationService;

    // Each reservation has its own transaction, so a failure doesn't stop the others and is tried again next time
    // Waits after the startup, so the payments made while the service was stopped are consumed first
    @Scheduled(initialDelayString = "${hotel-reservation.reservation.expiration-initial-delay}", fixedDelayString = "${hotel-reservation.reservation.expiration-interval}")
    public void expireReservations() {
        for (Long id : repository.findExpiredIds(LocalDateTime.now(), BATCH_SIZE)) {
            try {
                reservationService.expireReservation(id);
            } catch (RuntimeException exception) {
                log.warn("WARNING - Reservation {} not expired, it will be tried again", id, exception);
            }
        }
    }
}
