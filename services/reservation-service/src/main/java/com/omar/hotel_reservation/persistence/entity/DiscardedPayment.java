package com.omar.hotel_reservation.persistence.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Data
@AllArgsConstructor
@NoArgsConstructor
@Table(name = "tb_discarded_payment")
public class DiscardedPayment {

    @Id
    private Long paymentId;

    private Long reservationId;

    private LocalDateTime discardedAt;
}
