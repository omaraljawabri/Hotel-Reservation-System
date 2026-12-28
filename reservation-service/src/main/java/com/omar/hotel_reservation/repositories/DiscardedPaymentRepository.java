package com.omar.hotel_reservation.repositories;

import com.omar.hotel_reservation.entities.DiscardedPayment;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DiscardedPaymentRepository extends JpaRepository<DiscardedPayment, Long> {
}
