package com.omar.hotel_reservation.mappers;

import com.omar.hotel_reservation.dtos.request.ReservationRequestDTO;
import com.omar.hotel_reservation.dtos.response.*;
import com.omar.hotel_reservation.entities.Reservation;
import com.omar.hotel_reservation.entities.Status;
import com.omar.hotel_reservation.infra.security.AuthenticatedUser;
import com.omar.hotel_reservation.kafka.ReservationKafka;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Service
public class ReservationMapper {

    public Reservation toReservation(ReservationRequestDTO reservationRequestDTO, AuthenticatedUser user){
        return Reservation.builder()
                .hotelId(reservationRequestDTO.hotelId())
                .roomId(reservationRequestDTO.roomId())
                .userId(user.id())
                .guestFirstName(user.firstName())
                .guestLastName(user.lastName())
                .guestEmail(user.email())
                .checkInDate(reservationRequestDTO.checkInDate())
                .checkOutDate(reservationRequestDTO.checkOutDate())
                .build();
    }

    public ReservationResponseDTO toReservationResponse(Reservation reservation, HotelResponseDTO hotelResponseDTO, RoomResponseDTO roomResponseDTO) {
        return new ReservationResponseDTO(
                reservation.getId(),
                reservation.getHotelId(),
                reservation.getRoomId(),
                reservation.getUserId(),
                reservation.getCheckInDate(),
                reservation.getCheckOutDate(),
                reservation.getBookingDate(),
                reservation.getStatus(),
                reservation.getTotalAmount(),
                reservation.getCurrency(),
                getExpiresAt(reservation),
                toGuestResponse(reservation),
                hotelResponseDTO,
                roomResponseDTO
        );
    }

    public UserReservationResponseDTO toUserReservationResponse(Reservation reservation, HotelResponseDTO hotelResponseDTO,
                                                                RoomResponseDTO roomResponseDTO){
        return new UserReservationResponseDTO(
                reservation.getId(),
                reservation.getHotelId(),
                reservation.getRoomId(),
                reservation.getUserId(),
                reservation.getCheckInDate(),
                reservation.getCheckOutDate(),
                reservation.getBookingDate(),
                reservation.getStatus(),
                reservation.getTotalAmount(),
                reservation.getCurrency(),
                getExpiresAt(reservation),
                hotelResponseDTO,
                roomResponseDTO
        );
    }

    public ReservationGetResponseDTO toReservationGetResponse(Reservation reservation){
        return new ReservationGetResponseDTO(
                reservation.getId(),
                reservation.getHotelId(),
                reservation.getRoomId(),
                reservation.getUserId(),
                reservation.getCheckInDate(),
                reservation.getCheckOutDate(),
                reservation.getBookingDate(),
                reservation.getCancellationDate(),
                reservation.getStatus(),
                reservation.getTotalAmount(),
                reservation.getCurrency(),
                getExpiresAt(reservation),
                toGuestResponse(reservation)
        );
    }

    public AvailableRoomResponseDTO toAvailableRoomResponse(RoomResponseDTO roomResponseDTO, BigDecimal totalAmount){
        return new AvailableRoomResponseDTO(
                roomResponseDTO.id(),
                roomResponseDTO.roomNumber(),
                roomResponseDTO.hotelId(),
                roomResponseDTO.capacity(),
                roomResponseDTO.type(),
                roomResponseDTO.pricePerNight(),
                totalAmount,
                roomResponseDTO.currency()
        );
    }

    public ReservationKafka toReservationKafka(Reservation reservation, HotelResponseDTO hotelResponseDTO, RoomResponseDTO roomResponseDTO){
        return new ReservationKafka(
                reservation.getId(),
                reservation.getGuestFirstName(),
                reservation.getGuestLastName(),
                reservation.getGuestEmail(),
                roomResponseDTO.roomNumber(),
                hotelResponseDTO.name(),
                hotelResponseDTO.country(),
                hotelResponseDTO.state(),
                hotelResponseDTO.city(),
                reservation.getCheckInDate(),
                reservation.getCheckOutDate(),
                getExpiresAt(reservation)
        );
    }

    // The deadline only makes sense while the payment is expected
    private LocalDateTime getExpiresAt(Reservation reservation){
        return reservation.getStatus() == Status.PENDING ? reservation.getExpiresAt() : null;
    }

    private GuestResponseDTO toGuestResponse(Reservation reservation){
        return new GuestResponseDTO(
                reservation.getGuestFirstName(),
                reservation.getGuestLastName(),
                reservation.getGuestEmail()
        );
    }
}
