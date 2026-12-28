package com.omar.hotel_reservation.services;

import com.omar.hotel_reservation.clients.HotelClient;
import com.omar.hotel_reservation.clients.RoomClient;
import com.omar.hotel_reservation.dtos.request.ReservationPutRequestDTO;
import com.omar.hotel_reservation.dtos.request.ReservationRequestDTO;
import com.omar.hotel_reservation.dtos.response.*;
import com.omar.hotel_reservation.entities.Reservation;
import com.omar.hotel_reservation.entities.Status;
import com.omar.hotel_reservation.exceptions.BusinessException;
import com.omar.hotel_reservation.exceptions.EntityDoesntBelongException;
import com.omar.hotel_reservation.infra.security.AuthenticatedUser;
import com.omar.hotel_reservation.kafka.CancelReservationProducer;
import com.omar.hotel_reservation.kafka.ConfirmReservationProducer;
import com.omar.hotel_reservation.kafka.ReservationKafka;
import com.omar.hotel_reservation.mappers.ReservationMapper;
import com.omar.hotel_reservation.repositories.ReservationRepository;
import com.omar.hotel_reservation.utils.HotelStatus;
import com.omar.hotel_reservation.utils.RoomStatus;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ReservationService {

    private static final int MAX_YEARS_AHEAD = 2;

    private final ReservationRepository repository;
    private final HotelClient hotelClient;
    private final RoomClient roomClient;
    private final ReservationMapper mapper;
    private final ConfirmReservationProducer confirmReservationProducer;
    private final CancelReservationProducer cancelReservationProducer;

    @Transactional
    public ReservationResponseDTO createReservation(ReservationRequestDTO reservationRequestDTO, AuthenticatedUser user) {
        validatePeriod(reservationRequestDTO.checkInDate(), reservationRequestDTO.checkOutDate());
        HotelResponseDTO hotelResponseDTO = validateHotel(reservationRequestDTO.hotelId());
        RoomResponseDTO roomResponseDTO = validateRoomOfHotel(hotelResponseDTO, reservationRequestDTO.roomId());
        Reservation reservation = mapper.toReservation(reservationRequestDTO, user);
        reservation.setStatus(Status.PENDING);
        reservation.setBookingDate(LocalDateTime.now());
        setTotal(reservation, roomResponseDTO);
        Reservation reservationSaved = saveReservation(reservation);
        confirmReservationProducer.sendConfirmReservationTopic(new ReservationKafka(
                reservation.getGuestFirstName(),
                reservation.getGuestLastName(),
                reservation.getGuestEmail(),
                roomResponseDTO.roomNumber(),
                hotelResponseDTO.name(),
                hotelResponseDTO.country(),
                hotelResponseDTO.state(),
                hotelResponseDTO.city(),
                reservation.getCheckInDate(),
                reservation.getCheckOutDate()
        ));
        return mapper.toReservationResponse(reservationSaved, hotelResponseDTO, roomResponseDTO);
    }

    public List<AvailableRoomResponseDTO> findAvailableRooms(Long hotelId, LocalDate checkInDate, LocalDate checkOutDate) {
        validatePeriod(checkInDate, checkOutDate);
        if (validateHotel(hotelId).status() != HotelStatus.ACTIVE){
            return List.of();
        }
        List<RoomResponseDTO> rooms = roomClient.findRoomsInOperation(hotelId);
        Set<Long> reservedRoomIds = repository.findReservedRoomIds(rooms.stream().map(RoomResponseDTO::id).toList(), checkInDate, checkOutDate);
        return rooms.stream()
                .filter(room -> !reservedRoomIds.contains(room.id()))
                .map(room -> mapper.toAvailableRoomResponse(room, calculateTotal(room, checkInDate, checkOutDate)))
                .toList();
    }

    public List<UserReservationResponseDTO> findByUserId(UUID userId) {
        List<Reservation> reservations = repository.findAllByUserId(userId);
        return forEachReservation(reservations);
    }

    public List<UserReservationResponseDTO> findConfirmedByUserId(UUID userId) {
        List<Reservation> reservations = repository.findAllByUserIdAndStatus(userId, Status.CONFIRMED);
        return forEachReservation(reservations);
    }

    @Transactional
    public void cancelReservation(Long id, AuthenticatedUser user) {
        Reservation reservation = findAccessibleReservation(id, user);
        if (!reservation.getCheckInDate().isAfter(LocalDate.now())){
            throw new BusinessException("Your reservation time has already started, you can no longer cancel the reservation");
        }
        if (repository.cancel(id, LocalDateTime.now()) == 0){
            throw new BusinessException(String.format("Reservation with id %d is already cancelled", id));
        }
        HotelResponseDTO hotelResponseDTO = validateHotel(reservation.getHotelId());
        RoomResponseDTO roomResponseDTO = validateRoom(reservation.getRoomId());
        cancelReservationProducer.sendCancelReservationTopic(new ReservationKafka(
                reservation.getGuestFirstName(),
                reservation.getGuestLastName(),
                reservation.getGuestEmail(),
                roomResponseDTO.roomNumber(),
                hotelResponseDTO.name(),
                hotelResponseDTO.country(),
                hotelResponseDTO.state(),
                hotelResponseDTO.city(),
                reservation.getCheckInDate(),
                reservation.getCheckOutDate()
        ));
    }

    public ReservationGetResponseDTO findById(Long id, AuthenticatedUser user) {
        return mapper.toReservationGetResponse(findAccessibleReservation(id, user));
    }

    // The reservation is locked, so a simultaneous cancellation isn't overwritten
    @Transactional
    public void updateReservation(ReservationPutRequestDTO reservationPutRequestDTO) {
        Reservation reservation = repository.findWithLockById(reservationPutRequestDTO.id())
                .orElseThrow(() -> new EntityNotFoundException(String.format("Entity with id: %d, not found", reservationPutRequestDTO.id())));
        if (reservationPutRequestDTO.status() == Status.CANCELLED){
            repository.cancel(reservation.getId(), LocalDateTime.now());
            return;
        }
        if (reservation.getStatus() == Status.CANCELLED){
            throw new BusinessException(String.format("Reservation with id %d is cancelled and can't be changed", reservation.getId()));
        }
        if (!hasExpectedTotal(reservation, reservationPutRequestDTO)){
            throw new BusinessException(String.format("The total of the reservation with id %d has changed", reservation.getId()));
        }
        if (reservation.getStatus() == Status.CONFIRMED && reservationPutRequestDTO.status() == Status.PENDING){
            throw new BusinessException(String.format("Reservation with id %d is already confirmed", reservation.getId()));
        }
        LocalDate currentCheckInDate = reservation.getCheckInDate();
        if (changeStay(reservation, reservationPutRequestDTO)){
            validatePeriod(reservation.getCheckInDate(), reservation.getCheckOutDate());
            // A stay that has already started can still have the date of check out changed
            if (!reservation.getCheckInDate().equals(currentCheckInDate) && reservation.getCheckInDate().isBefore(LocalDate.now())){
                throw new BusinessException("Date of check in can't be in the past");
            }
            RoomResponseDTO roomResponseDTO = validateRoomOfHotel(validateHotel(reservation.getHotelId()), reservation.getRoomId());
            // After the payment, the total is the amount that was paid
            if (reservation.getStatus() == Status.PENDING){
                setTotal(reservation, roomResponseDTO);
            }
        }
        if (reservationPutRequestDTO.status() != null){
            reservation.setStatus(reservationPutRequestDTO.status());
        }
        saveReservation(reservation);
    }

    private boolean hasExpectedTotal(Reservation reservation, ReservationPutRequestDTO reservationPutRequestDTO){
        BigDecimal amount = reservationPutRequestDTO.expectedTotalAmount();
        String currency = reservationPutRequestDTO.expectedCurrency();
        return (amount == null || (reservation.getTotalAmount() != null && amount.compareTo(reservation.getTotalAmount()) == 0))
                && (currency == null || currency.equals(reservation.getCurrency()));
    }

    private boolean changeStay(Reservation reservation, ReservationPutRequestDTO reservationPutRequestDTO){
        Long hotelId = Objects.requireNonNullElse(reservationPutRequestDTO.hotelId(), reservation.getHotelId());
        Long roomId = Objects.requireNonNullElse(reservationPutRequestDTO.roomId(), reservation.getRoomId());
        LocalDate checkInDate = Objects.requireNonNullElse(reservationPutRequestDTO.checkInDate(), reservation.getCheckInDate());
        LocalDate checkOutDate = Objects.requireNonNullElse(reservationPutRequestDTO.checkOutDate(), reservation.getCheckOutDate());
        boolean isChanged = !hotelId.equals(reservation.getHotelId()) || !roomId.equals(reservation.getRoomId())
                || !checkInDate.equals(reservation.getCheckInDate()) || !checkOutDate.equals(reservation.getCheckOutDate());
        reservation.setHotelId(hotelId);
        reservation.setRoomId(roomId);
        reservation.setCheckInDate(checkInDate);
        reservation.setCheckOutDate(checkOutDate);
        return isChanged;
    }

    // Another user's reservation is answered as not found, so its existence isn't revealed
    private Reservation findAccessibleReservation(Long id, AuthenticatedUser user){
        return repository.findById(id)
                .filter(reservation -> user.canAccess(reservation.getUserId()))
                .orElseThrow(() -> new EntityNotFoundException(String.format("Reservation with id: %d, not found", id)));
    }

    // The query gives the answer in the usual case, and the exclusion constraint refuses a simultaneous reservation
    private Reservation saveReservation(Reservation reservation){
        BusinessException notAvailable = new BusinessException(String.format("Room with id: %d is not available from %s to %s",
                reservation.getRoomId(), reservation.getCheckInDate(), reservation.getCheckOutDate()));
        try {
            if (repository.existsInPeriod(reservation.getId(), reservation.getRoomId(), reservation.getCheckInDate(), reservation.getCheckOutDate())){
                throw notAvailable;
            }
            return repository.saveAndFlush(reservation);
        } catch (DataIntegrityViolationException | PessimisticLockingFailureException exception) {
            throw notAvailable;
        }
    }

    // Kept in the reservation, so a new price for the room doesn't change what was agreed with the guest
    private void setTotal(Reservation reservation, RoomResponseDTO roomResponseDTO){
        reservation.setTotalAmount(calculateTotal(roomResponseDTO, reservation.getCheckInDate(), reservation.getCheckOutDate()));
        reservation.setCurrency(roomResponseDTO.currency());
    }

    private BigDecimal calculateTotal(RoomResponseDTO roomResponseDTO, LocalDate checkInDate, LocalDate checkOutDate){
        return roomResponseDTO.pricePerNight().multiply(BigDecimal.valueOf(ChronoUnit.DAYS.between(checkInDate, checkOutDate)));
    }

    private void validatePeriod(LocalDate checkInDate, LocalDate checkOutDate){
        if (!checkOutDate.isAfter(checkInDate)){
            throw new BusinessException("Date of check out must be after the date of check in");
        }
        if (checkOutDate.isAfter(LocalDate.now().plusYears(MAX_YEARS_AHEAD))){
            throw new BusinessException(String.format("Date of check out must be within the next %d years", MAX_YEARS_AHEAD));
        }
    }

    private HotelResponseDTO validateHotel(Long hotelId){
        return hotelClient.findHotelById(hotelId)
                .orElseThrow(() -> new EntityNotFoundException(String.format("Hotel with id: %d, not found", hotelId)));
    }

    private RoomResponseDTO validateRoom(Long roomId){
        return roomClient.findRoomById(roomId)
                .orElseThrow(() -> new EntityNotFoundException(String.format("Room with id: %d, not found", roomId)));
    }

    private RoomResponseDTO validateRoomOfHotel(HotelResponseDTO hotelResponseDTO, Long roomId){
        RoomResponseDTO roomResponseDTO = validateRoom(roomId);
        if (!Objects.equals(roomResponseDTO.hotelId(), hotelResponseDTO.id())){
            throw new EntityDoesntBelongException(String.format("Room with id: %d doesn't belong to Hotel with id: %d", roomResponseDTO.id(), hotelResponseDTO.id()));
        }
        if (roomResponseDTO.status() != RoomStatus.AVAILABLE || hotelResponseDTO.status() != HotelStatus.ACTIVE){
            throw new BusinessException(String.format("Room with id: %d or Hotel with id: %d are not available", roomResponseDTO.id(), hotelResponseDTO.id()));
        }
        return roomResponseDTO;
    }

    private List<UserReservationResponseDTO> forEachReservation(List<Reservation> reservations){
        List<UserReservationResponseDTO> userReservationResponseDTOS = new ArrayList<>();
        for (Reservation reservation : reservations){
            HotelResponseDTO hotelResponseDTO = validateHotel(reservation.getHotelId());
            RoomResponseDTO roomResponseDTO = validateRoom(reservation.getRoomId());
            userReservationResponseDTOS.add(mapper.toUserReservationResponse(reservation, hotelResponseDTO, roomResponseDTO));
        }
        return userReservationResponseDTOS;
    }
}
