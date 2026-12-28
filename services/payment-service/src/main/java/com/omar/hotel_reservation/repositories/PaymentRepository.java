package com.omar.hotel_reservation.repositories;

import com.omar.hotel_reservation.entities.Payment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    // The condition is checked by the database, so only one of the simultaneous requests refunds the payment
    @Modifying(clearAutomatically = true)
    @Query("UPDATE Payment p SET p.status = PaymentStatus.REFUNDED, p.refundDate = :refundDate " +
            "WHERE p.id = :id AND p.status = PaymentStatus.COMPLETED")
    int refund(@Param("id") Long id, @Param("refundDate") LocalDateTime refundDate);
}
