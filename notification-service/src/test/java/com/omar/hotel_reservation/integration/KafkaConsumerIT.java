package com.omar.hotel_reservation.integration;

import com.omar.hotel_reservation.entities.NotificationType;
import com.omar.hotel_reservation.repositories.NotificationRepository;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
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
        assertThat(repository.findAll()).singleElement()
                .satisfies(notification -> assertThat(notification.getType()).isEqualTo(notificationType));
    }

    @Test
    @DisplayName("message without email is saved once and doesn't block the next one")
    void consume_SkipsEmail_WhenGuestHasNoEmail() {
        publish("cancel-reservation-topic", "reservationKafka", """
                {"roomNumber": 101, "hotelName": "Hotel", "checkInDate": "2025-02-01", "checkOutDate": "2025-02-05"}
                """);
        publish("cancel-reservation-topic", "reservationKafka", PAYLOADS.get("reservationKafka"));

        verify(mailSender, timeout(20000)).send(any(MimeMessage.class));
        assertThat(repository.count()).isEqualTo(2);
    }

    private void publish(String topic, String type){
        publish(topic, type, PAYLOADS.get(type));
    }

    private void publish(String topic, String type, String payload){
        Map<String, Object> properties = Map.of(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers());
        try (KafkaProducer<String, String> producer = new KafkaProducer<>(properties, new StringSerializer(), new StringSerializer())) {
            ProducerRecord<String, String> message = new ProducerRecord<>(topic, payload);
            message.headers().add("__TypeId__", type.getBytes());
            producer.send(message);
        }
    }
}
