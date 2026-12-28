package com.omar.hotel_reservation.integration.internal.messaging;

import com.omar.hotel_reservation.persistence.entity.Notification;
import com.omar.hotel_reservation.persistence.repository.NotificationRepository;
import com.omar.hotel_reservation.shared.enums.NotificationType;
import com.omar.hotel_reservation.testcontainer.AbstractIntegrationTest;
import jakarta.mail.SendFailedException;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.*;

class KafkaConsumerIT extends AbstractIntegrationTest {

    private static final Map<String, String> PAYLOADS = Map.of(
            "reservationKafka", """
                    {"firstName": "Ana", "lastName": "Silva", "email": "ana@example.com", "roomNumber": 101, "hotelName": "Hotel",
                     "country": "Brasil", "state": "GO", "city": "Goiania", "checkInDate": "2027-01-10", "checkOutDate": "2027-01-12"}
                    """,
            "paymentKafka", """
                    {"firstName": "Ana", "lastName": "Silva", "email": "ana@example.com", "method": "CREDIT_CARD", "amount": 350.00,
                     "currency": "BRL", "paymentDate": "2027-01-01T10:00:00", "hotelName": "Hotel", "roomNumber": 101}
                    """);

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private NotificationRepository repository;

    @MockitoBean
    private JavaMailSender mailSender;

    @BeforeEach
    void setup(){
        repository.deleteAll();
        when(mailSender.createMimeMessage()).thenAnswer(invocation -> new MimeMessage((Session) null));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "confirm-reservation-topic, reservationKafka, CONFIRM_RESERVATION, Confirm reservation",
            "cancel-reservation-topic, reservationKafka, CANCEL_RESERVATION, Cancel reservation",
            "expire-reservation-topic, reservationKafka, EXPIRE_RESERVATION, Reservation expired",
            "payment-confirmation-topic, paymentKafka, CONFIRM_PAYMENT, Payment confirmation",
            "payment-refund-topic, paymentKafka, REFUND_PAYMENT, Payment refund"
    })
    @DisplayName("consumer saves the notification and sends the email of each topic")
    void consume_SendsEmail_WhenMessageIsReceived(String topic, String type, NotificationType notificationType, String subject) throws Exception {
        publish(topic, type);

        ArgumentCaptor<MimeMessage> email = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender, timeout(20000)).send(email.capture());
        assertThat(email.getValue().getSubject()).isEqualTo(subject);
        assertThat(email.getValue().getFrom()[0]).hasToString("no-reply@hotel-reservation.local");
        assertThat(email.getValue().getAllRecipients()[0]).hasToString("ana@example.com");
        await().atMost(Duration.ofSeconds(10)).until(() -> repository.count() == 1);
        assertThat(repository.findAll()).singleElement()
                .satisfies(notification -> assertThat(notification.getType()).isEqualTo(notificationType));
    }

    @Test
    @DisplayName("message that can't be read goes to the dead letter topic and doesn't block the next one")
    void consume_ReadsNextMessage_WhenMessageIsInvalid() {
        publish("cancel-reservation-topic", null, "not a json");
        publish("cancel-reservation-topic", "reservationKafka");

        verify(mailSender, timeout(20000)).send(any(MimeMessage.class));
        assertThat(consume("cancel-reservation-topic-dlt")).isEqualTo("not a json");
    }

    @Test
    @DisplayName("email refused by the mail server or with an invalid address goes to the dead letter topic and doesn't block the next one")
    void consume_ReadsNextMessage_WhenEmailIsRejected() throws Exception {
        String payload = PAYLOADS.get("reservationKafka");
        SendFailedException refused = new SendFailedException("550 User unknown", null, null, null,
                new InternetAddress[]{new InternetAddress("ana@example.com")});
        doThrow(new MailSendException("Refused", null, Map.of("message", refused))).doNothing().when(mailSender).send(any(MimeMessage.class));

        publish("confirm-reservation-topic", null, payload);
        publish("confirm-reservation-topic", null, payload.replace("ana@example.com", "not an email @"));
        publish("confirm-reservation-topic", null, payload);

        await().atMost(Duration.ofSeconds(20)).until(() -> repository.count() == 1);
        verify(mailSender, times(2)).send(any(MimeMessage.class));
        assertThat(consume("confirm-reservation-topic-dlt")).contains("ana@example.com");
    }

    @Test
    @DisplayName("email is sent again when the mail server fails")
    void consume_SendsEmailAgain_WhenMailServerFails() {
        doThrow(new MailSendException("Mail server is unavailable")).doNothing().when(mailSender).send(any(MimeMessage.class));

        publish("cancel-reservation-topic", "reservationKafka");

        verify(mailSender, timeout(20000).times(2)).send(any(MimeMessage.class));
        await().atMost(Duration.ofSeconds(10)).until(() -> repository.count() == 1);
    }

    @Test
    @DisplayName("repeated event sends only one email")
    void consume_SendsEmailOnce_WhenEventIsRepeated() {
        String eventId = UUID.randomUUID().toString();
        publish("payment-refund-topic", eventId, PAYLOADS.get("paymentKafka"), "eventId");
        publish("payment-refund-topic", eventId, PAYLOADS.get("paymentKafka"), "eventId");
        publish("payment-refund-topic", "paymentKafka");

        await().atMost(Duration.ofSeconds(20)).until(() -> repository.count() == 2);
        verify(mailSender, times(2)).send(any(MimeMessage.class));
        assertThat(repository.existsByEventId(eventId)).isTrue();
        assertThat(mongoTemplate.indexOps(Notification.class).getIndexInfo()).anyMatch(index -> index.isIndexForFields(List.of("eventId")));
    }

    @Test
    @DisplayName("message without email is saved once and doesn't block the next one")
    void consume_SkipsEmail_WhenGuestHasNoEmail() {
        publish("cancel-reservation-topic", "reservationKafka", """
                {"roomNumber": 101, "hotelName": "Hotel", "checkInDate": "2025-02-01", "checkOutDate": "2025-02-05"}
                """);
        publish("cancel-reservation-topic", "reservationKafka", PAYLOADS.get("reservationKafka"));

        verify(mailSender, timeout(20000)).send(any(MimeMessage.class));
        await().atMost(Duration.ofSeconds(10)).until(() -> repository.count() == 2);
    }

    private void publish(String topic, String type){
        publish(topic, type, PAYLOADS.get(type));
    }

    private String consume(String topic){
        Map<String, Object> properties = Map.of(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, UUID.randomUUID().toString(), ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(properties, new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of(topic));
            return consumer.poll(Duration.ofSeconds(15)).iterator().next().value();
        }
    }

    private void publish(String topic, String type, String payload){
        publish(topic, type, payload, "__TypeId__");
    }

    private void publish(String topic, String headerValue, String payload, String header){
        Map<String, Object> properties = Map.of(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers());
        try (KafkaProducer<String, String> producer = new KafkaProducer<>(properties, new StringSerializer(), new StringSerializer())) {
            ProducerRecord<String, String> message = new ProducerRecord<>(topic, payload);
            if (headerValue != null) {
                message.headers().add(header, headerValue.getBytes());
            }
            producer.send(message);
        }
    }
}
