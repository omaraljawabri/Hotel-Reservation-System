package com.omar.hotel_reservation.integration;

import com.omar.hotel_reservation.clients.HotelClient;
import com.omar.hotel_reservation.clients.RoomClient;
import com.omar.hotel_reservation.dtos.response.HotelResponseDTO;
import com.omar.hotel_reservation.dtos.response.RoomResponseDTO;
import com.omar.hotel_reservation.entities.Reservation;
import com.omar.hotel_reservation.entities.Status;
import com.omar.hotel_reservation.repositories.ReservationRepository;
import com.omar.hotel_reservation.utils.*;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.client.circuitbreaker.NoFallbackAvailableException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.HttpClientErrorException;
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

import static com.omar.hotel_reservation.utils.TokenUtils.USER_ID;
import static com.omar.hotel_reservation.utils.TokenUtils.bearerToken;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.assertj.core.api.Assertions.assertThat;

class ReservationControllerIT extends AbstractIntegrationTest {

    private static final String ROOT_URL = "/api/v1/reservation";

    private static final HotelResponseDTO HOTEL = new HotelResponseDTO(1L, "Hotel", null, null,
            "Brasil", "GO", "Goiania", null, HotelStatus.ACTIVE, HotelCategory.FIVE_STAR);

    private static final BigDecimal PRICE = new BigDecimal("175.50");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ReservationRepository repository;

    @MockitoBean
    private HotelClient hotelClient;

    @MockitoBean
    private RoomClient roomClient;

    @Test
    @DisplayName("createReservation returns 201 and publishes the reservation topic")
    void createReservation_PublishesTopic_WhenRoomIsAvailable() throws Exception {
        mockHotelAndRoom(RoomStatus.AVAILABLE);
        LocalDate checkIn = LocalDate.now().plusDays(10);

        mockMvc.perform(post(ROOT_URL).header("Authorization", bearerToken("USER"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"hotelId": 1, "roomId": 1, "checkInDate": "%s", "checkOutDate": "%s"}
                                """.formatted(checkIn, checkIn.plusDays(2))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.userId").value(USER_ID.toString()))
                .andExpect(jsonPath("$.guest.email").value("ana@example.com"))
                .andExpect(jsonPath("$.totalAmount").value(351.00))
                .andExpect(jsonPath("$.currency").value("BRL"));

        ConsumerRecord<String, String> message = consume("confirm-reservation-topic");
        assertThat(message.value()).contains("ana@example.com", "\"checkInDate\":\"" + checkIn + "\"");
        assertThat(new String(message.headers().lastHeader("__TypeId__").value())).isEqualTo("reservationKafka");
    }

    @ParameterizedTest(name = "check in {0} days from now, check out {1} days from now")
    @CsvSource({"-1, 2", "10, 10", "10, 9"})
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
        mockMvc.perform(post(ROOT_URL).header("Authorization", bearerToken("SERVICE"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest(name = "{0} {1} -> {2}")
    @CsvSource({"OWNER, USER, 200", "ANOTHER, USER, 404", "ANOTHER, ADMIN, 200", "ANOTHER, SERVICE, 200"})
    @DisplayName("findReservationById is allowed only to the owner, ADMIN and SERVICE")
    void findReservationById_ReturnsReservation_WhenCallerHasAccess(String caller, String role, int status) throws Exception {
        Long id = repository.save(createReservation(Status.PENDING)).getId();

        mockMvc.perform(get(ROOT_URL + "/" + id).header("Authorization", bearerToken(callerId(caller), role)))
                .andExpect(status().is(status));
    }

    @ParameterizedTest(name = "{0} {1} -> {2}")
    @CsvSource({"OWNER, USER, 200", "ANOTHER, USER, 404", "ANOTHER, ADMIN, 200", "ANOTHER, SERVICE, 403"})
    @DisplayName("cancelReservation is allowed only to the owner and ADMIN")
    void cancelReservation_CancelsReservation_WhenCallerHasAccess(String caller, String role, int status) throws Exception {
        mockHotelAndRoom(RoomStatus.RESERVED);
        Long id = repository.save(createReservation(Status.PENDING)).getId();

        mockMvc.perform(post(ROOT_URL + "/cancel/" + id).header("Authorization", bearerToken(callerId(caller), role)))
                .andExpect(status().is(status));

        assertThat(repository.findById(id).orElseThrow().getStatus())
                .isEqualTo(status == 200 ? Status.CANCELLED : Status.PENDING);
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({"USER, 403", "ADMIN, 200", "SERVICE, 200"})
    @DisplayName("updateReservation is allowed only to ADMIN and SERVICE")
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

    @Test
    @DisplayName("me returns only the reservations of the authenticated user")
    void findMyReservations_ReturnsOwnReservations_WhenUserIsAuthenticated() throws Exception {
        mockHotelAndRoom(RoomStatus.RESERVED);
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
        when(hotelClient.findHotelById(anyLong())).thenReturn(Optional.of(HOTEL));
        when(roomClient.findRoomById(anyLong())).thenReturn(Optional.of(new RoomResponseDTO(1L, 101, 1L, 2, RoomType.DOUBLE, RoomStatus.AVAILABLE, PRICE, "BRL")));
        UUID migratedUserId = repository.findById(1L).orElseThrow().getUserId();

        mockMvc.perform(get(ROOT_URL + "/user/" + migratedUserId).header("Authorization", bearerToken("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].checkInDate").value("2025-02-01"));
        mockMvc.perform(get(ROOT_URL + "/user/" + migratedUserId).header("Authorization", bearerToken("USER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(head(ROOT_URL + "/user/" + migratedUserId).header("Authorization", bearerToken("USER")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("cancelReservation is accepted only once when requests arrive at the same time")
    void cancelReservation_CancelsOnce_WhenRequestsAreSimultaneous() throws Exception {
        mockHotelAndRoom(RoomStatus.RESERVED);
        Long id = repository.save(createReservation(Status.PENDING)).getId();

        List<Integer> statuses = performAtTheSameTime(() -> mockMvc.perform(post(ROOT_URL + "/cancel/" + id)
                .header("Authorization", bearerToken("USER"))).andReturn().getResponse().getStatus());

        assertThat(statuses).containsOnlyOnce(200).containsOnly(200, 400);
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

    @Test
    @DisplayName("createReservation returns 404 when the room no longer exists")
    void createReservation_Returns404_WhenRoomNoLongerExists() throws Exception {
        mockHotelAndRoom(RoomStatus.AVAILABLE);
        doThrow(new NoFallbackAvailableException("No fallback available", HttpClientErrorException.create(HttpStatus.NOT_FOUND,
                "Not Found", HttpHeaders.EMPTY, new byte[0], null))).when(roomClient).updateRoom(any());

        mockMvc.perform(post(ROOT_URL).header("Authorization", bearerToken("USER"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"hotelId": 1, "roomId": 1, "checkInDate": "%s", "checkOutDate": "%s"}
                                """.formatted(LocalDate.now().plusDays(10), LocalDate.now().plusDays(12))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.statusCode").value(404));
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
        when(roomClient.findRoomById(1L)).thenAnswer(invocation -> {
            Thread.sleep(200);
            return Optional.of(new RoomResponseDTO(1L, 101, 1L, 2, RoomType.DOUBLE, status, PRICE, "BRL"));
        });
    }

    private Reservation createReservation(Status status){
        LocalDate checkIn = LocalDate.now().plusDays(10);
        return Reservation.builder().hotelId(1L).roomId(1L).userId(USER_ID).guestFirstName("Ana").guestLastName("Silva")
                .guestEmail("ana@example.com").checkInDate(checkIn).checkOutDate(checkIn.plusDays(2))
                .bookingDate(LocalDateTime.now()).status(status).build();
    }

    private ConsumerRecord<String, String> consume(String topic){
        Map<String, Object> properties = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, UUID.randomUUID().toString(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(properties, new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of(topic));
            ConsumerRecords<String, String> records = consumer.poll(Duration.ofSeconds(15));
            assertThat(records.count()).isPositive();
            return records.iterator().next();
        }
    }
}
