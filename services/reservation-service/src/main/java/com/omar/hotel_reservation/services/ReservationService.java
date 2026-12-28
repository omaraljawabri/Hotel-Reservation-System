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
import com.omar.hotel_reservation.kafka.ExpireReservationProducer;
import com.omar.hotel_reservation.mappers.ReservationMapper;
import com.omar.hotel_reservation.repositories.ReservationRepository;
import com.omar.hotel_reservation.utils.HotelStatus;
import com.omar.hotel_reservation.utils.RoomStatus;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class ReservationService {

    private static final int MAX_YEARS_AHEAD = 2;
    private static final int MAX_IDS_PER_REQUEST = 100;

    private final ReservationRepository repository;
    private final HotelClient hotelClient;
    private final RoomClient roomClient;
    private final ReservationMapper mapper;
    private final ConfirmReservationProducer confirmReservationProducer;
    private final CancelReservationProducer cancelReservationProducer;
    private final ExpireReservationProducer expireReservationProducer;

    @Value("${hotel-reservation.reservation.expiration}")
    private Duration expiration;

    @Transactional
    public ReservationResponseDTO createReservation(ReservationRequestDTO reservationRequestDTO, AuthenticatedUser user) {
        validatePeriod(reservationRequestDTO.checkInDate(), reservationRequestDTO.checkOutDate());
        HotelResponseDTO hotelResponseDTO = validateHotel(reservationRequestDTO.hotelId());
        RoomResponseDTO roomResponseDTO = validateRoomOfHotel(hotelResponseDTO, reservationRequestDTO.roomId());
        Reservation reservation = mapper.toReservation(reservationRequestDTO, user);
        reservation.setStatus(Status.PENDING);
        reservation.setBookingDate(LocalDateTime.now());
        reservation.setExpiresAt(reservation.getBookingDate().plus(expiration));
        setTotal(reservation, roomResponseDTO);
        Reservation reservationSaved = saveReservation(reservation);
        confirmReservationProducer.sendConfirmReservationTopic(mapper.toReservationKafka(reservationSaved, hotelResponseDTO, roomResponseDTO));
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
        return toUserReservations(reservations);
    }

    public List<UserReservationResponseDTO> findConfirmedByUserId(UUID userId) {
        List<Reservation> reservations = repository.findAllByUserIdAndStatus(userId, Status.CONFIRMED);
        return toUserReservations(reservations);
    }

    @Transactional
    public void cancelReservation(Long id, AuthenticatedUser user) {
        Reservation reservation = findAccessibleReservation(id, user, "reservation:cancel-all");
        if (!reservation.getCheckInDate().isAfter(LocalDate.now())){
            throw new BusinessException("Your reservation time has already started, you can no longer cancel the reservation");
        }
        if (repository.cancel(id, LocalDateTime.now()) == 0){
            throw new BusinessException(String.format("Reservation with id %d is already cancelled", id));
        }
        HotelResponseDTO hotelResponseDTO = validateHotel(reservation.getHotelId());
        RoomResponseDTO roomResponseDTO = validateRoom(reservation.getRoomId());
        cancelReservationProducer.sendCancelReservationTopic(mapper.toReservationKafka(reservation, hotelResponseDTO, roomResponseDTO));
    }

    @Transactional
    public void expireReservation(Long id) {
        if (repository.expire(id, LocalDateTime.now()) == 0){
            return;
        }
        Reservation reservation = repository.findById(id).orElseThrow();
        expireReservationProducer.sendExpireReservationTopic(mapper.toReservationKafka(reservation,
                validateHotel(reservation.getHotelId()), validateRoom(reservation.getRoomId())));
    }

    public ReservationGetResponseDTO findById(Long id, AuthenticatedUser user) {
        return mapper.toReservationGetResponse(findAccessibleReservation(id, user, "reservation:read-all"));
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
    private Reservation findAccessibleReservation(Long id, AuthenticatedUser user, String permissionForAll){
        return repository.findById(id)
                .filter(reservation -> user.canAccess(reservation.getUserId(), permissionForAll))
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
                .orElseThrow(() -> hotelNotFound(hotelId));
    }

    private RoomResponseDTO validateRoom(Long roomId){
        return roomClient.findRoomById(roomId)
                .orElseThrow(() -> roomNotFound(roomId));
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

    private List<UserReservationResponseDTO> toUserReservations(List<Reservation> reservations){
        Map<Long, HotelResponseDTO> hotels = findByIds(reservations.stream().map(Reservation::getHotelId), hotelClient::findHotelsByIds, HotelResponseDTO::id);
        Map<Long, RoomResponseDTO> rooms = findByIds(reservations.stream().map(Reservation::getRoomId), roomClient::findRoomsByIds, RoomResponseDTO::id);
        return reservations.stream()
                .map(reservation -> mapper.toUserReservationResponse(reservation,
                        Optional.ofNullable(hotels.get(reservation.getHotelId())).orElseThrow(() -> hotelNotFound(reservation.getHotelId())),
                        Optional.ofNullable(rooms.get(reservation.getRoomId())).orElseThrow(() -> roomNotFound(reservation.getRoomId()))))
                .toList();
    }

    private <T> Map<Long, T> findByIds(Stream<Long> ids, Function<List<Long>, List<T>> search, Function<T, Long> toId){
        List<Long> distinctIds = ids.distinct().toList();
        Map<Long, T> found = new HashMap<>();
        for (int start = 0; start < distinctIds.size(); start += MAX_IDS_PER_REQUEST){
            search.apply(distinctIds.subList(start, Math.min(start + MAX_IDS_PER_REQUEST, distinctIds.size())))
                    .forEach(item -> found.put(toId.apply(item), item));
        }
        return found;
    }

    private EntityNotFoundException hotelNotFound(Long hotelId){
        return new EntityNotFoundException(String.format("Hotel with id: %d, not found", hotelId));
    }

    private EntityNotFoundException roomNotFound(Long roomId){
        return new EntityNotFoundException(String.format("Room with id: %d, not found", roomId));
    }
}
