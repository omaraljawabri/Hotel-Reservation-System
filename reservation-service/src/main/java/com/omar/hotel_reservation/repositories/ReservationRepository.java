package com.omar.hotel_reservation.repositories;

import com.omar.hotel_reservation.entities.Reservation;
import com.omar.hotel_reservation.entities.Status;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Reservation> findWithLockById(Long id);
    List<Reservation> findAllByUserId(UUID userId);
    List<Reservation> findAllByUserIdAndStatus(UUID userId, Status status);
    @Query("SELECT COUNT(r) > 0 FROM Reservation r WHERE r.roomId = :roomId AND r.status <> Status.CANCELLED " +
            "AND (:ignoredId IS NULL OR r.id <> :ignoredId) " +
            "AND r.checkInDate < :checkOutDate AND r.checkOutDate > :checkInDate")
    boolean existsInPeriod(@Param("ignoredId") Long ignoredId, @Param("roomId") Long roomId, @Param("checkInDate") LocalDate checkInDate, @Param("checkOutDate") LocalDate checkOutDate);

    @Query("SELECT r.roomId FROM Reservation r WHERE r.roomId IN :roomIds AND r.status <> Status.CANCELLED " +
            "AND r.checkInDate < :checkOutDate AND r.checkOutDate > :checkInDate")
    Set<Long> findReservedRoomIds(@Param("roomIds") List<Long> roomIds, @Param("checkInDate") LocalDate checkInDate, @Param("checkOutDate") LocalDate checkOutDate);

    // The condition is checked by the database, so only one of the simultaneous requests cancels the reservation
    @Modifying(clearAutomatically = true)
    @Query("UPDATE Reservation r SET r.status = Status.CANCELLED, r.cancellationDate = :cancellationDate " +
            "WHERE r.id = :id AND r.status <> Status.CANCELLED")
    int cancel(@Param("id") Long id, @Param("cancellationDate") LocalDateTime cancellationDate);

    @Query("SELECT r.id FROM Reservation r WHERE r.status = Status.PENDING AND r.expiresAt < :dateTime ORDER BY r.expiresAt")
    List<Long> findExpiredIds(@Param("dateTime") LocalDateTime dateTime, Limit limit);

    // A reservation paid after the search is no longer pending
    @Modifying(clearAutomatically = true)
    @Query("UPDATE Reservation r SET r.status = Status.CANCELLED, r.cancellationDate = :cancellationDate " +
            "WHERE r.id = :id AND r.status = Status.PENDING")
    int expire(@Param("id") Long id, @Param("cancellationDate") LocalDateTime cancellationDate);
}
