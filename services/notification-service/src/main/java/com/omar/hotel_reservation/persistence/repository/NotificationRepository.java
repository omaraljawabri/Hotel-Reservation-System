package com.omar.hotel_reservation.persistence.repository;

import com.omar.hotel_reservation.persistence.entity.Notification;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface NotificationRepository extends MongoRepository<Notification, String> {
    boolean existsByEventId(String eventId);
}
