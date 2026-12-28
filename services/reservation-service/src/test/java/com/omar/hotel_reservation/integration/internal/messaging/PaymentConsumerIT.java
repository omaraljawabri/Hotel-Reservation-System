package com.omar.hotel_reservation.integration.internal.messaging;

import com.omar.hotel_reservation.persistence.entity.Reservation;
import com.omar.hotel_reservation.persistence.repository.ReservationRepository;
import com.omar.hotel_reservation.shared.enums.Status;
import com.omar.hotel_reservation.testcontainer.AbstractIntegrationTest;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

class PaymentConsumerIT extends AbstractIntegrationTest {

    private static final String CONFIRMATION = "payment-confirmation-topic";

    private static final String REFUND = "payment-refund-topic";

    private static final AtomicLong IDS = new AtomicLong(5000);

    @Autowired
    private ReservationRepository repository;

    @Autowired
    private KafkaTemplate<Object, Object> kafkaTemplate;

    private Consumer<String, String> consumer;

    private final List<ConsumerRecord<String, String>> received = new ArrayList<>();

    @BeforeEach
    void setup(){
        consumer = new KafkaConsumer<>(Map.of("bootstrap.servers", kafka.getBootstrapServers(), "group.id", UUID.randomUUID().toString(),
                "auto.offset.reset", "earliest"), new StringDeserializer(), new StringDeserializer());
        consumer.subscribe(List.of("payment-refused-topic", CONFIRMATION + "-dlt"));
    }

    @AfterEach
    void close(){
        consumer.close();
    }

    @Test
    @DisplayName("payment confirms the reservation and its refund cancels it, even when the events are repeated")
    void consume_ConfirmsAndCancelsReservation_WhenEventsAreRepeated() {
        Long paymentId = IDS.incrementAndGet();
        Reservation reservation = save(Status.PENDING, null);

        publish(CONFIRMATION, reservation.getId(), paymentId, "351.00");
        publish(CONFIRMATION, reservation.getId(), paymentId, "351.00");
        awaitStatus(reservation, Status.CONFIRMED);
        assertThat(repository.findById(reservation.getId()).orElseThrow().getPaymentId()).isEqualTo(paymentId);

        publish(REFUND, reservation.getId(), paymentId, "351.00");
        publish(REFUND, reservation.getId(), paymentId, "351.00");
        awaitStatus(reservation, Status.CANCELLED);
        assertThat(repository.findById(reservation.getId()).orElseThrow().getCancellationDate()).isNotNull();
        waitForNextMessages();
        assertThat(refused(paymentId)).isZero();
    }

    @ParameterizedTest(name = "{0}, paid by {1}, {2}")
    @CsvSource({"CANCELLED, , 351.00", "PENDING, , 350.99", "CONFIRMED, 1, 351.00"})
    @DisplayName("payment is refused when the reservation can't be confirmed by it")
    void consume_RefusesPayment_WhenReservationCantBeConfirmed(Status status, Long currentPaymentId, String amount) {
        Long paymentId = IDS.incrementAndGet();
        Reservation reservation = save(status, currentPaymentId);

        publish(CONFIRMATION, reservation.getId(), paymentId, amount);

        await().atMost(Duration.ofSeconds(20)).until(() -> refused(paymentId) == 1);
        assertThat(repository.findById(reservation.getId()).orElseThrow().getStatus()).isEqualTo(status);

        publish(REFUND, reservation.getId(), paymentId, amount);
        waitForNextMessages();
        assertThat(repository.findById(reservation.getId()).orElseThrow().getStatus()).isEqualTo(status);
    }

    @Test
    @DisplayName("reservation is cancelled and never confirmed when the refund arrives before the confirmation")
    void consume_CancelsReservation_WhenRefundArrivesFirst() {
        Long paymentId = IDS.incrementAndGet();
        Reservation reservation = save(Status.PENDING, null);

        publish(REFUND, reservation.getId(), paymentId, "351.00");
        awaitStatus(reservation, Status.CANCELLED);
        publish(CONFIRMATION, reservation.getId(), paymentId, "351.00");
        waitForNextMessages();

        assertThat(repository.findById(reservation.getId()).orElseThrow().getStatus()).isEqualTo(Status.CANCELLED);
        assertThat(refused(paymentId)).isZero();
    }

    @Test
    @DisplayName("reservation confirmed by an ADMIN is kept when a payment with another total is refused and refunded")
    void consume_KeepsReservation_WhenItWasConfirmedByAdmin() {
        Long paymentId = IDS.incrementAndGet();
        Reservation reservation = save(Status.CONFIRMED, null);

        publish(CONFIRMATION, reservation.getId(), paymentId, "100.00");
        await().atMost(Duration.ofSeconds(20)).until(() -> refused(paymentId) == 1);
        publish(REFUND, reservation.getId(), paymentId, "100.00");
        waitForNextMessages();

        assertThat(repository.findById(reservation.getId()).orElseThrow().getStatus()).isEqualTo(Status.CONFIRMED);
    }

    @Test
    @DisplayName("repeated confirmation isn't refused after the user cancels the reservation")
    void consume_IgnoresConfirmation_WhenItIsRepeatedAfterCancellation() {
        Long paymentId = IDS.incrementAndGet();
        Reservation reservation = save(Status.CANCELLED, paymentId);

        publish(CONFIRMATION, reservation.getId(), paymentId, "351.00");
        waitForNextMessages();

        assertThat(refused(paymentId)).isZero();
    }

    @Test
    @DisplayName("payment of a reservation that doesn't exist is refused")
    void consume_RefusesPayment_WhenReservationDoesntExist() {
        Long paymentId = IDS.incrementAndGet();

        publish(CONFIRMATION, 999999L, paymentId, "351.00");

        await().atMost(Duration.ofSeconds(20)).until(() -> refused(paymentId) == 1);
    }

    @Test
    @DisplayName("refund cancels a reservation confirmed before the payments were made by events")
    void consume_CancelsReservation_WhenItHasNoPaymentId() {
        Reservation reservation = save(Status.CONFIRMED, null);

        publish(REFUND, reservation.getId(), IDS.incrementAndGet(), "351.00");

        awaitStatus(reservation, Status.CANCELLED);
    }

    @Test
    @DisplayName("messages of the previous version are ignored and unreadable ones don't block the next")
    void consume_ReadsNextMessage_WhenMessageIsInvalid() {
        Reservation reservation = save(Status.PENDING, null);

        kafkaTemplate.send(CONFIRMATION, "{\"firstName\": \"Ana\", \"amount\": 10}");
        kafkaTemplate.send(CONFIRMATION, "not a json " + reservation.getId());
        publish(CONFIRMATION, reservation.getId(), IDS.incrementAndGet(), "351.00");

        awaitStatus(reservation, Status.CONFIRMED);
        await().atMost(Duration.ofSeconds(20)).until(() -> poll().stream()
                .anyMatch(message -> message.value().equals("not a json " + reservation.getId())));
        assertThat(received).noneMatch(message -> message.value().contains("\"amount\": 10}"));
    }

    private void waitForNextMessages(){
        for (String topic : List.of(CONFIRMATION, REFUND)) {
            Reservation last = save(topic.equals(REFUND) ? Status.CONFIRMED : Status.PENDING, null);
            publish(topic, last.getId(), IDS.incrementAndGet(), "351.00");
            awaitStatus(last, topic.equals(REFUND) ? Status.CANCELLED : Status.CONFIRMED);
        }
    }

    private void awaitStatus(Reservation reservation, Status status){
        await().atMost(Duration.ofSeconds(20)).until(() -> repository.findById(reservation.getId()).orElseThrow().getStatus() == status);
    }

    private long refused(Long paymentId){
        return poll().stream().filter(message -> message.topic().equals("payment-refused-topic")
                && message.value().contains("\"paymentId\":" + paymentId)).count();
    }

    private List<ConsumerRecord<String, String>> poll(){
        consumer.poll(Duration.ofMillis(300)).forEach(received::add);
        return received;
    }

    private void publish(String topic, Long reservationId, Long paymentId, String amount){
        kafkaTemplate.send(topic, reservationId.toString(), """
                {"paymentId": %d, "reservationId": %d, "firstName": "Ana", "email": "ana@example.com", "method": "PAYPAL",
                 "amount": %s, "currency": "BRL", "paymentDate": "2027-01-01T10:00:00", "roomNumber": 101}
                """.formatted(paymentId, reservationId, amount));
    }

    private Reservation save(Status status, Long paymentId){
        LocalDate checkIn = LocalDate.now().plusDays(10);
        return repository.save(Reservation.builder().hotelId(1L).roomId(IDS.incrementAndGet()).userId(UUID.randomUUID())
                .checkInDate(checkIn).checkOutDate(checkIn.plusDays(2)).bookingDate(LocalDateTime.now()).status(status)
                .totalAmount(new BigDecimal("351.00")).currency("BRL").paymentId(paymentId).build());
    }
}
