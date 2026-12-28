package com.omar.hotel_reservation.persistence.entity;

import com.omar.hotel_reservation.shared.enums.Status;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
@Table(name = "tb_reservation")
public class Reservation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long hotelId;

    private Long roomId;

    private UUID userId;

    private String guestFirstName;

    private String guestLastName;

    private String guestEmail;

    private LocalDate checkInDate;

    private LocalDate checkOutDate;

    private LocalDateTime bookingDate;

    private LocalDateTime cancellationDate;

    @Enumerated(EnumType.STRING)
    private Status status;

    private BigDecimal totalAmount;

    private String currency;

    private Long paymentId;

    private LocalDateTime expiresAt;
}
