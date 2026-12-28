package com.omar.hotel_reservation.persistence.repository;

import com.omar.hotel_reservation.persistence.entity.Room;
import com.omar.hotel_reservation.shared.enums.RoomStatus;
import com.omar.hotel_reservation.shared.enums.RoomType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RoomRepository extends JpaRepository<Room, Long> {
    Page<Room> findAllByHotelId(Long hotelId, Pageable pageable);
    List<Room> findAllByHotelIdAndStatus(Long hotelId, RoomStatus status);
    List<Room> findAllByType(RoomType type);
}
