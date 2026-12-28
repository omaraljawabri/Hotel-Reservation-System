package com.omar.hotel_reservation.integration;

import com.jayway.jsonpath.JsonPath;
import com.omar.hotel_reservation.clients.HotelClient;
import com.omar.hotel_reservation.clients.ReservationClient;
import com.omar.hotel_reservation.clients.RoomClient;
import com.omar.hotel_reservation.dtos.response.*;
import com.omar.hotel_reservation.entities.Payment;
import com.omar.hotel_reservation.entities.PaymentMethod;
import com.omar.hotel_reservation.entities.PaymentStatus;
import com.omar.hotel_reservation.repositories.OutboxEventRepository;
import com.omar.hotel_reservation.repositories.PaymentRepository;
import com.omar.hotel_reservation.utils.*;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.client.circuitbreaker.NoFallbackAvailableException;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.web.servlet.MockMvc;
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
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

class PaymentControllerIT extends AbstractIntegrationTest {

    private static final String ROOT_URL = "/api/v1/payment";

    private static final Long RESERVATION_ID = 1L;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PaymentRepository repository;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Autowired
    private KafkaTemplate<Object, Object> kafkaTemplate;

    @BeforeEach
    void setup(){
        repository.deleteAll();
    }

    @MockitoBean
    private ReservationClient reservationClient;

    @MockitoBean
    private HotelClient hotelClient;

    @MockitoBean
    private RoomClient roomClient;

    @Test
    @DisplayName("reservationPayment charges the total of the reservation, no matter what the client sends, and publishes the topic")
    void reservationPayment_PublishesTopic_WhenReservationIsPending() throws Exception {
        mockClients(ReservationStatus.PENDING);

        String response = mockMvc.perform(post(ROOT_URL).header("Authorization", bearerToken("USER"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"reservationId": %d, "amount": 0.01, "currency": "USD", "paymentMethod": "CREDIT_CARD"}
                                """.formatted(RESERVATION_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.amount").value(351.00))
                .andExpect(jsonPath("$.currency").value("BRL"))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andReturn().getResponse().getContentAsString();

        ConsumerRecord<String, String> message = consume("payment-confirmation-topic", "\"paymentId\":" + JsonPath.read(response, "$.id") + ",");
        assertThat(message.value()).contains("ana@example.com", "CREDIT_CARD");
        assertThat(message.value()).contains("\"reservationId\":" + RESERVATION_ID);
        assertThat(message.key()).isEqualTo(RESERVATION_ID.toString());
        assertThat(UUID.fromString(new String(message.headers().lastHeader("eventId").value()))).isNotNull();
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({"USER, 404", "ADMIN, 200", "payment-service, 403"})
    @DisplayName("reservationPayment is denied to other users and to services")
    void reservationPayment_ReturnsPayment_WhenCallerHasAccess(String role, int status) throws Exception {
        mockClients(ReservationStatus.PENDING);

        mockMvc.perform(post(ROOT_URL).header("Authorization", bearerToken(UUID.randomUUID(), role))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"reservationId": %d, "paymentMethod": "CREDIT_CARD"}
                                """.formatted(RESERVATION_ID)))
                .andExpect(status().is(status));
    }

    @Test
    @DisplayName("reservationPayment is accepted only once when requests arrive at the same time")
    void reservationPayment_PaysOnce_WhenRequestsAreSimultaneous() throws Exception {
        mockClients(ReservationStatus.PENDING);

        List<Integer> statuses = performAtTheSameTime(() -> mockMvc.perform(post(ROOT_URL)
                .header("Authorization", bearerToken("USER")).contentType(MediaType.APPLICATION_JSON).content("""
                        {"reservationId": %d, "paymentMethod": "CREDIT_CARD"}
                        """.formatted(RESERVATION_ID))).andReturn().getResponse().getStatus());

        assertThat(statuses).containsOnlyOnce(200).containsOnly(200, 400);
        assertThat(repository.count()).isEqualTo(1);
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({"USER, 404", "ADMIN, 200", "payment-service, 403"})
    @DisplayName("refundPayment is denied to other users and to services")
    void refundPayment_RefundsPayment_WhenCallerHasAccess(String role, int status) throws Exception {
        mockClients(ReservationStatus.CONFIRMED);

        assertThat(refund(savePayment(), bearerToken(UUID.randomUUID(), role))).isEqualTo(status);
    }

    @Test
    @DisplayName("refundPayment is accepted only once when requests arrive at the same time")
    void refundPayment_RefundsOnce_WhenRequestsAreSimultaneous() throws Exception {
        mockClients(ReservationStatus.CONFIRMED);
        Long id = savePayment();

        List<Integer> statuses = performAtTheSameTime(() -> refund(id, bearerToken("USER")));

        assertThat(statuses).containsOnlyOnce(200).containsOnly(200, 400);
    }

    private Long savePayment(){
        return savePayment(RESERVATION_ID);
    }

    private Long savePayment(Long reservationId){
        return repository.save(Payment.builder().reservationId(reservationId).userId(USER_ID).amount(BigDecimal.TEN).currency("BRL")
                .paymentDate(LocalDateTime.now()).paymentMethod(PaymentMethod.CREDIT_CARD).status(PaymentStatus.COMPLETED).build()).getId();
    }

    private int refund(Long id, String token) throws Exception {
        return mockMvc.perform(post(ROOT_URL + "/refund").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"paymentId": %d, "reservationId": %d}
                        """.formatted(id, RESERVATION_ID))).andReturn().getResponse().getStatus();
    }

    @Test
    @DisplayName("reservationPayment returns 503 when reservation-service is unavailable")
    void reservationPayment_Returns503_WhenReservationServiceIsUnavailable() throws Exception {
        when(reservationClient.findReservationById(RESERVATION_ID)).thenThrow(new NoFallbackAvailableException("No fallback available", new IOException()));

        mockMvc.perform(post(ROOT_URL).header("Authorization", bearerToken("USER"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"reservationId": %d, "paymentMethod": "CREDIT_CARD"}
                                """.formatted(RESERVATION_ID)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.statusCode").value(503));
    }

    @Test
    @DisplayName("refused payment is refunded once, even when the event is repeated")
    void consume_RefundsPayment_WhenPaymentIsRefused() {
        Long id = savePayment();
        String event = """
                {"paymentId": %d, "reservationId": %d, "firstName": "Ana", "email": "ana@example.com", "method": "PAYPAL", "amount": 10,
                 "currency": "BRL", "paymentDate": "2027-01-01T10:00:00"}
                """.formatted(id, RESERVATION_ID);
        Long lastId = savePayment(2L);

        kafkaTemplate.send("payment-refused-topic", event);
        kafkaTemplate.send("payment-refused-topic", event);
        kafkaTemplate.send("payment-refused-topic", event.replace("\"paymentId\": " + id, "\"paymentId\": " + lastId));

        await().atMost(Duration.ofSeconds(20)).until(() -> findStatus(lastId) == PaymentStatus.REFUNDED && outboxEventRepository.count() == 0);
        assertThat(findStatus(id)).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(consumeAll("payment-refund-topic")).filteredOn(message -> message.value().contains("\"paymentId\":" + id)).hasSize(1);
    }

    private PaymentStatus findStatus(Long id){
        return repository.findById(id).orElseThrow().getStatus();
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

    private void mockClients(ReservationStatus status){
        LocalDate checkIn = LocalDate.now().plusDays(10);
        when(reservationClient.findReservationById(RESERVATION_ID)).thenReturn(Optional.of(
                new ReservationResponseDTO(RESERVATION_ID, 1L, 1L, USER_ID, checkIn, checkIn.plusDays(2), null, null, status,
                        new BigDecimal("351.00"), "BRL", new GuestResponseDTO("Ana", "Silva", "ana@example.com"))));
        when(hotelClient.findHotelById(1L)).thenReturn(Optional.of(new HotelResponseDTO(1L, "Hotel", null,
                null, "Brasil", "GO", "Goiania", null, HotelStatus.ACTIVE, HotelCategory.FIVE_STAR)));
        when(roomClient.findRoomById(1L)).thenAnswer(invocation -> {
            Thread.sleep(200);
            return Optional.of(new RoomResponseDTO(1L, 101, 1L, 2, RoomType.DOUBLE, RoomStatus.AVAILABLE));
        });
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

    private List<ConsumerRecord<String, String>> consumeAll(String topic){
        Map<String, Object> properties = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, UUID.randomUUID().toString(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(properties, new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of(topic));
            List<ConsumerRecord<String, String>> records = new ArrayList<>();
            consumer.poll(Duration.ofSeconds(15)).forEach(records::add);
            assertThat(records).isNotEmpty();
            return records;
        }
    }
}
