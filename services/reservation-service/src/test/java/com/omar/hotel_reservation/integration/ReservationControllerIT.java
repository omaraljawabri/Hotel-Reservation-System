package com.omar.hotel_reservation.integration;

import com.jayway.jsonpath.JsonPath;
import com.omar.hotel_reservation.clients.HotelClient;
import com.omar.hotel_reservation.clients.RoomClient;
import com.omar.hotel_reservation.dtos.response.HotelResponseDTO;
import com.omar.hotel_reservation.dtos.response.RoomResponseDTO;
import com.omar.hotel_reservation.entities.Reservation;
import com.omar.hotel_reservation.entities.Status;
import com.omar.hotel_reservation.repositories.ReservationRepository;
import com.omar.hotel_reservation.services.ReservationExpirationService;
import com.omar.hotel_reservation.utils.*;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.client.circuitbreaker.NoFallbackAvailableException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;

import static com.omar.hotel_reservation.utils.TokenUtils.USER_ID;
import static com.omar.hotel_reservation.utils.TokenUtils.bearerToken;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.assertj.core.api.Assertions.assertThat;

class ReservationControllerIT extends AbstractIntegrationTest {

    private static final String ROOT_URL = "/api/v1/reservation";

    private static final HotelResponseDTO HOTEL = new HotelResponseDTO(1L, "Hotel", null, null,
            "Brasil", "GO", "Goiania", null, HotelStatus.ACTIVE, HotelCategory.FIVE_STAR);

    private static final BigDecimal PRICE = new BigDecimal("175.50");

    // Each test uses its own room, so the reservations of one don't get in the way of the others
    private static final AtomicLong ROOM_IDS = new AtomicLong(1000);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ReservationRepository repository;

    @Autowired
    private ReservationExpirationService expirationService;

    @MockitoBean
    private HotelClient hotelClient;

    @MockitoBean
    private RoomClient roomClient;

    @Test
    @DisplayName("createReservation returns 201 and publishes the reservation topic")
    void createReservation_PublishesTopic_WhenRoomIsAvailable() throws Exception {
        mockHotelAndRoom(RoomStatus.AVAILABLE);
        LocalDate checkIn = LocalDate.now().plusDays(10);

        String response = mockMvc.perform(post(ROOT_URL).header("Authorization", bearerToken("USER"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"hotelId": 1, "roomId": 1, "checkInDate": "%s", "checkOutDate": "%s"}
                                """.formatted(checkIn, checkIn.plusDays(2))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.userId").value(USER_ID.toString()))
                .andExpect(jsonPath("$.guest.email").value("ana@example.com"))
                .andExpect(jsonPath("$.totalAmount").value(351.00))
                .andExpect(jsonPath("$.currency").value("BRL"))
                .andExpect(jsonPath("$.expiresAt").isNotEmpty())
                .andReturn().getResponse().getContentAsString();

        Integer id = JsonPath.read(response, "$.id");
        ConsumerRecord<String, String> message = consume("confirm-reservation-topic", "\"reservationId\":" + id + ",");
        assertThat(message.value()).contains("ana@example.com", "\"checkInDate\":\"" + checkIn + "\"");
        assertThat(UUID.fromString(new String(message.headers().lastHeader("eventId").value()))).isNotNull();
    }

    @ParameterizedTest(name = "check in {0} days from now, check out {1} days from now")
    @CsvSource({"-1, 2", "10, 10", "10, 9", "10, 740"})
    @DisplayName("createReservation returns 400 when the period is invalid")
    void createReservation_ReturnsBadRequest_WhenPeriodIsInvalid(int checkIn, int checkOut) throws Exception {
        mockHotelAndRoom(RoomStatus.AVAILABLE);

        mockMvc.perform(post(ROOT_URL).header("Authorization", bearerToken("USER"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"hotelId": 1, "roomId": 1, "checkInDate": "%s", "checkOutDate": "%s"}
                                """.formatted(LocalDate.now().plusDays(checkIn), LocalDate.now().plusDays(checkOut))))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("createReservation returns 403 when caller is a service")
    void createReservation_ReturnsForbidden_WhenCallerIsService() throws Exception {
        mockMvc.perform(post(ROOT_URL).header("Authorization", bearerToken("payment-service"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest(name = "{0} {1} -> {2}")
    @CsvSource({"OWNER, USER, 200", "ANOTHER, USER, 404", "ANOTHER, ADMIN, 200", "ANOTHER, payment-service, 200", "ANOTHER, room-service, 403"})
    @DisplayName("findReservationById is allowed only to the owner, ADMIN and payment-service")
    void findReservationById_ReturnsReservation_WhenCallerHasAccess(String caller, String role, int status) throws Exception {
        Long id = repository.save(createReservation(Status.PENDING)).getId();

        mockMvc.perform(get(ROOT_URL + "/" + id).header("Authorization", bearerToken(callerId(caller), role)))
                .andExpect(status().is(status));
    }

    @ParameterizedTest(name = "{0} {1} -> {2}")
    @CsvSource({"OWNER, USER, 200", "ANOTHER, USER, 404", "ANOTHER, ADMIN, 200", "ANOTHER, payment-service, 403"})
    @DisplayName("cancelReservation is allowed only to the owner and ADMIN")
    void cancelReservation_CancelsReservation_WhenCallerHasAccess(String caller, String role, int status) throws Exception {
        mockHotelAndRoom(RoomStatus.AVAILABLE);
        Long id = repository.save(createReservation(Status.PENDING)).getId();

        mockMvc.perform(post(ROOT_URL + "/cancel/" + id).header("Authorization", bearerToken(callerId(caller), role)))
                .andExpect(status().is(status));

        assertThat(repository.findById(id).orElseThrow().getStatus())
                .isEqualTo(status == 200 ? Status.CANCELLED : Status.PENDING);
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({"USER, 403", "ADMIN, 200", "payment-service, 403"})
    @DisplayName("updateReservation is allowed only to ADMIN")
    void updateReservation_ConfirmsReservation_WhenCallerHasAccess(String role, int status) throws Exception {
        Long id = repository.save(createReservation(Status.PENDING)).getId();

        mockMvc.perform(put(ROOT_URL).header("Authorization", bearerToken(role))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"id": %d, "status": "CONFIRMED"}
                                """.formatted(id)))
                .andExpect(status().is(status));

        assertThat(repository.findById(id).orElseThrow().getStatus())
                .isEqualTo(status == 200 ? Status.CONFIRMED : Status.PENDING);
    }

    @ParameterizedTest(name = "{0}: {1} nights -> {2}")
    @CsvSource({"PENDING, 4, 702.00", "CONFIRMED, 4, 351.00", "PENDING, 2, 351.00"})
    @DisplayName("updateReservation recalculates the total only before the payment")
    void updateReservation_RecalculatesTotal_WhenReservationIsPending(Status status, int nights, BigDecimal total) throws Exception {
        mockHotelAndRoom(RoomStatus.AVAILABLE);
        Reservation reservation = repository.save(createReservation(status));

        assertThat(update("""
                {"id": %d, "checkOutDate": "%s"}
                """.formatted(reservation.getId(), reservation.getCheckInDate().plusDays(nights)))).isEqualTo(200);

        Reservation updated = repository.findById(reservation.getId()).orElseThrow();
        assertThat(updated.getCheckOutDate()).isEqualTo(reservation.getCheckInDate().plusDays(nights));
        assertThat(updated.getTotalAmount()).isEqualByComparingTo(total);
    }

    @Test
    @DisplayName("updateReservation returns 400 when the new room is reserved in the period or the period is invalid")
    void updateReservation_ReturnsBadRequest_WhenRoomIsNotAvailable() throws Exception {
        mockHotelAndRoom(RoomStatus.AVAILABLE);
        Reservation reservation = repository.save(createReservation(Status.PENDING));
        Reservation another = repository.save(createReservation(Status.CONFIRMED));

        assertThat(update("""
                {"id": %d, "roomId": %d}
                """.formatted(reservation.getId(), another.getRoomId()))).isEqualTo(400);
        assertThat(update("""
                {"id": %d, "checkOutDate": "%s"}
                """.formatted(reservation.getId(), reservation.getCheckInDate()))).isEqualTo(400);
        assertThat(repository.findById(reservation.getId()).orElseThrow().getRoomId()).isEqualTo(reservation.getRoomId());
    }

    @Test
    @DisplayName("updateReservation doesn't bring a cancelled reservation back, and cancelling again changes nothing")
    void updateReservation_ReturnsBadRequest_WhenReservationIsCancelled() throws Exception {
        Reservation reservation = repository.save(createReservation(Status.CONFIRMED));
        String body = "{\"id\": " + reservation.getId() + ", \"status\": \"%s\"}";

        assertThat(update(body.formatted("CANCELLED"))).isEqualTo(200);
        LocalDateTime cancellationDate = repository.findById(reservation.getId()).orElseThrow().getCancellationDate();
        assertThat(cancellationDate).isNotNull();
        assertThat(update(body.formatted("CANCELLED"))).isEqualTo(200);
        assertThat(update(body.formatted("CONFIRMED"))).isEqualTo(400);

        Reservation cancelled = repository.findById(reservation.getId()).orElseThrow();
        assertThat(cancelled.getStatus()).isEqualTo(Status.CANCELLED);
        assertThat(cancelled.getCancellationDate()).isEqualTo(cancellationDate);
    }

    @Test
    @DisplayName("updateReservation refuses a check in in the past, but lets a stay in progress be extended")
    void updateReservation_ReturnsBadRequest_WhenNewCheckInIsInThePast() throws Exception {
        mockHotelAndRoom(RoomStatus.AVAILABLE);
        LocalDate yesterday = LocalDate.now().minusDays(1);
        Reservation future = repository.save(createReservation(Status.CONFIRMED));
        Reservation inProgress = createReservation(Status.CONFIRMED);
        inProgress.setCheckInDate(yesterday);
        inProgress = repository.save(inProgress);
        String body = "{\"id\": %d, \"checkInDate\": \"%s\", \"checkOutDate\": \"%s\"}";

        assertThat(update(body.formatted(future.getId(), yesterday, future.getCheckOutDate()))).isEqualTo(400);
        assertThat(update(body.formatted(inProgress.getId(), yesterday, inProgress.getCheckOutDate().plusDays(1)))).isEqualTo(200);
    }

    @Test
    @DisplayName("updateReservation doesn't bring a confirmed reservation back to pending")
    void updateReservation_ReturnsBadRequest_WhenReservationIsConfirmed() throws Exception {
        Long id = repository.save(createReservation(Status.CONFIRMED)).getId();

        assertThat(update("{\"id\": %d, \"status\": \"PENDING\"}".formatted(id))).isEqualTo(400);
        assertThat(repository.findById(id).orElseThrow().getStatus()).isEqualTo(Status.CONFIRMED);
    }

    @Test
    @DisplayName("me returns only the reservations of the authenticated user")
    void findMyReservations_ReturnsOwnReservations_WhenUserIsAuthenticated() throws Exception {
        mockHotelAndRoom(RoomStatus.AVAILABLE);
        UUID userId = UUID.randomUUID();
        Reservation pending = createReservation(Status.PENDING);
        Reservation confirmed = createReservation(Status.CONFIRMED);
        pending.setUserId(userId);
        confirmed.setUserId(userId);
        repository.saveAll(List.of(pending, confirmed, createReservation(Status.CONFIRMED)));

        mockMvc.perform(get(ROOT_URL + "/me").header("Authorization", bearerToken(userId, "USER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        mockMvc.perform(get(ROOT_URL + "/me/confirmed").header("Authorization", bearerToken(userId, "USER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(confirmed.getId()));
    }

    @Test
    @DisplayName("reservations of the old numeric users are kept and visible to ADMIN")
    void findReservationByUserId_ReturnsMigratedReservations_WhenUserIsAdmin() throws Exception {
        mockHotelAndRoom(RoomStatus.AVAILABLE);
        when(hotelClient.findHotelsByIds(anyList())).thenAnswer(invocation -> invocation.<List<Long>>getArgument(0).stream()
                .map(id -> new HotelResponseDTO(id, "Hotel", null, null, "Brasil", "GO", "Goiania", null, HotelStatus.ACTIVE, HotelCategory.FIVE_STAR)).toList());
        UUID migratedUserId = repository.findById(1L).orElseThrow().getUserId();

        mockMvc.perform(get(ROOT_URL + "/user/" + migratedUserId).header("Authorization", bearerToken("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].checkInDate").value("2025-02-01"));
        mockMvc.perform(get(ROOT_URL + "/user/" + migratedUserId).header("Authorization", bearerToken("USER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(ROOT_URL + "/user/" + migratedUserId).header("Authorization", bearerToken("payment-service")))
                .andExpect(status().isForbidden());
        mockMvc.perform(head(ROOT_URL + "/user/" + migratedUserId).header("Authorization", bearerToken("USER")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("cancelReservation is accepted only once when requests arrive at the same time")
    void cancelReservation_CancelsOnce_WhenRequestsAreSimultaneous() throws Exception {
        mockHotelAndRoom(RoomStatus.AVAILABLE);
        Long id = repository.save(createReservation(Status.PENDING)).getId();

        List<Integer> statuses = performAtTheSameTime(() -> mockMvc.perform(post(ROOT_URL + "/cancel/" + id)
                .header("Authorization", bearerToken("USER"))).andReturn().getResponse().getStatus());

        assertThat(statuses).containsOnlyOnce(200).containsOnly(200, 400);
    }

    @ParameterizedTest(name = "check in {0} days from now, check out {1} days from now -> {2}")
    @CsvSource({"10, 15, 400", "8, 11, 400", "14, 20, 400", "11, 12, 400", "8, 20, 400", "8, 10, 201", "15, 16, 201", "40, 42, 201"})
    @DisplayName("createReservation is refused only when the period overlaps another reservation of the room")
    void createReservation_ReturnsStatus_WhenRoomIsReservedFromDay10ToDay15(int checkIn, int checkOut, int status) throws Exception {
        mockHotelAndRoom(RoomStatus.AVAILABLE);
        Long roomId = ROOM_IDS.incrementAndGet();
        LocalDate today = LocalDate.now();
        assertThat(reserve(roomId, today.plusDays(10), today.plusDays(15))).isEqualTo(201);

        assertThat(reserve(roomId, today.plusDays(checkIn), today.plusDays(checkOut))).isEqualTo(status);
    }

    @RepeatedTest(5)
    @DisplayName("createReservation is accepted only once when requests arrive at the same time")
    void createReservation_ReservesOnce_WhenRequestsAreSimultaneous() throws Exception {
        mockHotelAndRoom(RoomStatus.AVAILABLE);
        Long roomId = ROOM_IDS.incrementAndGet();
        LocalDate checkIn = LocalDate.now().plusDays(10);

        List<Integer> statuses = performAtTheSameTime(() -> reserve(roomId, checkIn, checkIn.plusDays(2)));

        assertThat(statuses).containsOnlyOnce(201).containsOnly(201, 400);
    }

    @Test
    @DisplayName("findAvailableRooms returns the rooms without reservations in the period and the total of the stay")
    void findAvailableRooms_ReturnsFreeRooms_WhenHotelIsActive() throws Exception {
        mockHotelAndRoom(RoomStatus.AVAILABLE);
        Reservation reserved = repository.save(createReservation(Status.PENDING));
        Reservation cancelled = repository.save(createReservation(Status.CANCELLED));
        when(roomClient.findRoomsInOperation(1L)).thenReturn(List.of(
                createRoom(reserved.getRoomId(), RoomStatus.AVAILABLE), createRoom(cancelled.getRoomId(), RoomStatus.AVAILABLE)));

        findAvailableRooms(reserved.getCheckInDate().minusDays(1), reserved.getCheckInDate().plusDays(1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(cancelled.getRoomId()))
                .andExpect(jsonPath("$[0].totalAmount").value(351.00))
                .andExpect(jsonPath("$[0].currency").value("BRL"));
        findAvailableRooms(reserved.getCheckOutDate(), reserved.getCheckOutDate().plusDays(1))
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    @DisplayName("findAvailableRooms returns nothing when the hotel is inactive or has no rooms")
    void findAvailableRooms_ReturnsEmpty_WhenThereAreNoRooms() throws Exception {
        LocalDate checkIn = LocalDate.now().plusDays(10);
        when(hotelClient.findHotelById(1L)).thenReturn(Optional.of(HOTEL));
        findAvailableRooms(checkIn, checkIn.plusDays(1)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));

        when(hotelClient.findHotelById(1L)).thenReturn(Optional.of(new HotelResponseDTO(1L, "Hotel", null, null,
                "Brasil", "GO", "Goiania", null, HotelStatus.INACTIVE, HotelCategory.FIVE_STAR)));
        when(roomClient.findRoomsInOperation(1L)).thenReturn(List.of(createRoom(1L, RoomStatus.AVAILABLE)));
        findAvailableRooms(checkIn, checkIn.plusDays(1)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }

    @ParameterizedTest(name = "check in {0} days from now, check out {1} days from now")
    @CsvSource({"-1, 2", "10, 10", "10, 2000000000"})
    @DisplayName("findAvailableRooms returns 400 when the period is invalid")
    void findAvailableRooms_ReturnsBadRequest_WhenPeriodIsInvalid(int checkIn, int checkOut) throws Exception {
        findAvailableRooms(LocalDate.now().plusDays(checkIn), LocalDate.now().plusDays(checkOut)).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("reservation that wasn't paid in time expires and the others are kept, even if one of them fails")
    void expireReservations_CancelsReservation_WhenItWasNotPaidInTime() throws Exception {
        mockHotelAndRoom(RoomStatus.AVAILABLE);
        Reservation failing = saveWithDeadline(Status.PENDING, -2);
        Reservation expired = saveWithDeadline(Status.PENDING, -1);
        Reservation paid = saveWithDeadline(Status.CONFIRMED, -1);
        Reservation pending = saveWithDeadline(Status.PENDING, 10);
        when(roomClient.findRoomById(failing.getRoomId())).thenThrow(new NoFallbackAvailableException("No fallback available", new IOException()));

        expirationService.expireReservations();

        assertThat(findStatus(failing)).isEqualTo(Status.PENDING);
        assertThat(findStatus(expired)).isEqualTo(Status.CANCELLED);
        assertThat(findStatus(paid)).isEqualTo(Status.CONFIRMED);
        assertThat(findStatus(pending)).isEqualTo(Status.PENDING);
        assertThat(consume("expire-reservation-topic", "\"reservationId\":" + expired.getId() + ",").key()).isEqualTo(expired.getId().toString());
        assertThat(reserve(expired.getRoomId(), expired.getCheckInDate(), expired.getCheckOutDate())).isEqualTo(201);
        repository.deleteById(failing.getId());
    }

    @Test
    @DisplayName("cancelReservation releases the period for another reservation")
    void cancelReservation_ReleasesPeriod_WhenReservationIsCancelled() throws Exception {
        mockHotelAndRoom(RoomStatus.AVAILABLE);
        Reservation reservation = repository.save(createReservation(Status.CONFIRMED));
        assertThat(reserve(reservation.getRoomId(), reservation.getCheckInDate(), reservation.getCheckOutDate())).isEqualTo(400);

        mockMvc.perform(post(ROOT_URL + "/cancel/" + reservation.getId()).header("Authorization", bearerToken("USER")))
                .andExpect(status().isOk());

        assertThat(reserve(reservation.getRoomId(), reservation.getCheckInDate(), reservation.getCheckOutDate())).isEqualTo(201);
    }

    @Test
    @DisplayName("createReservation returns 503 when hotel-service is unavailable")
    void createReservation_Returns503_WhenHotelServiceIsUnavailable() throws Exception {
        when(hotelClient.findHotelById(1L)).thenThrow(new NoFallbackAvailableException("No fallback available", new IOException()));

        mockMvc.perform(post(ROOT_URL).header("Authorization", bearerToken("USER"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"hotelId": 1, "roomId": 1, "checkInDate": "%s", "checkOutDate": "%s"}
                                """.formatted(LocalDate.now().plusDays(10), LocalDate.now().plusDays(12))))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.statusCode").value(503));
    }

    private List<Integer> performAtTheSameTime(Callable<Integer> request) throws Exception {
        try (ExecutorService executor = Executors.newFixedThreadPool(5)) {
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> response : executor.invokeAll(Collections.nCopies(5, request))) {
                statuses.add(response.get());
            }
            return statuses;
        }
    }

    private UUID callerId(String caller){
        return caller.equals("OWNER") ? USER_ID : UUID.randomUUID();
    }

    private void mockHotelAndRoom(RoomStatus status){
        when(hotelClient.findHotelById(1L)).thenReturn(Optional.of(HOTEL));
        when(roomClient.findRoomById(anyLong())).thenAnswer(invocation -> {
            Thread.sleep(200);
            return Optional.of(createRoom(invocation.getArgument(0), status));
        });
        when(hotelClient.findHotelsByIds(List.of(1L))).thenReturn(List.of(HOTEL));
        when(roomClient.findRoomsByIds(anyList())).thenAnswer(invocation -> invocation.<List<Long>>getArgument(0).stream()
                .map(id -> createRoom(id, status)).toList());
    }

    private RoomResponseDTO createRoom(Long id, RoomStatus status){
        return new RoomResponseDTO(id, 101, 1L, 2, RoomType.DOUBLE, status, PRICE, "BRL");
    }

    private ResultActions findAvailableRooms(LocalDate checkIn, LocalDate checkOut) throws Exception {
        return mockMvc.perform(get(ROOT_URL + "/available-rooms").header("Authorization", bearerToken("USER"))
                .param("hotelId", "1").param("checkInDate", checkIn.toString()).param("checkOutDate", checkOut.toString()));
    }

    private int update(String json) throws Exception {
        return mockMvc.perform(put(ROOT_URL).header("Authorization", bearerToken("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content(json)).andReturn().getResponse().getStatus();
    }

    private Reservation saveWithDeadline(Status status, int minutesFromNow){
        Reservation reservation = createReservation(status);
        reservation.setExpiresAt(LocalDateTime.now().plusMinutes(minutesFromNow));
        return repository.save(reservation);
    }

    private Status findStatus(Reservation reservation){
        return repository.findById(reservation.getId()).orElseThrow().getStatus();
    }

    private int reserve(Long roomId, LocalDate checkIn, LocalDate checkOut) throws Exception {
        return mockMvc.perform(post(ROOT_URL).header("Authorization", bearerToken("USER"))
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"hotelId": 1, "roomId": %d, "checkInDate": "%s", "checkOutDate": "%s"}
                        """.formatted(roomId, checkIn, checkOut))).andReturn().getResponse().getStatus();
    }

    private Reservation createReservation(Status status){
        LocalDate checkIn = LocalDate.now().plusDays(10);
        return Reservation.builder().hotelId(1L).roomId(ROOM_IDS.incrementAndGet()).userId(USER_ID).guestFirstName("Ana").guestLastName("Silva")
                .guestEmail("ana@example.com").checkInDate(checkIn).checkOutDate(checkIn.plusDays(2))
                .bookingDate(LocalDateTime.now()).status(status).totalAmount(PRICE.multiply(BigDecimal.TWO)).currency("BRL").build();
    }

    // The topics are shared by the tests, so each one looks for its own event
    private ConsumerRecord<String, String> consume(String topic, String content){
        Map<String, Object> properties = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, UUID.randomUUID().toString(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(properties, new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of(topic));
            LocalDateTime deadline = LocalDateTime.now().plusSeconds(20);
            while (LocalDateTime.now().isBefore(deadline)) {
                for (ConsumerRecord<String, String> message : consumer.poll(Duration.ofSeconds(1))) {
                    if (message.value().contains(content)) {
                        return message;
                    }
                }
            }
        }
        throw new AssertionError("No message with " + content + " in " + topic);
    }
}
