package com.omar.hotel_reservation.persistence.repository;

import com.omar.hotel_reservation.persistence.entity.DiscardedPayment;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DiscardedPaymentRepository extends JpaRepository<DiscardedPayment, Long> {
}
