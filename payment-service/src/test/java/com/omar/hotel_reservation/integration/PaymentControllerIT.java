package com.omar.hotel_reservation.integration;

import com.omar.hotel_reservation.clients.HotelClient;
import com.omar.hotel_reservation.clients.ReservationClient;
import com.omar.hotel_reservation.clients.RoomClient;
import com.omar.hotel_reservation.dtos.response.*;
import com.omar.hotel_reservation.entities.Payment;
import com.omar.hotel_reservation.entities.PaymentMethod;
import com.omar.hotel_reservation.entities.PaymentStatus;
import com.omar.hotel_reservation.repositories.PaymentRepository;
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
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static com.omar.hotel_reservation.utils.TokenUtils.USER_ID;
import static com.omar.hotel_reservation.utils.TokenUtils.bearerToken;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.assertj.core.api.Assertions.assertThat;

class PaymentControllerIT extends AbstractIntegrationTest {

    private static final String ROOT_URL = "/api/v1/payment";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PaymentRepository repository;

    @MockitoBean
    private ReservationClient reservationClient;

    @MockitoBean
    private HotelClient hotelClient;

    @MockitoBean
    private RoomClient roomClient;

    @Test
    @DisplayName("reservationPayment saves the payment and publishes the confirmation topic")
    void reservationPayment_PublishesTopic_WhenReservationIsPending() throws Exception {
        mockClients();

        mockMvc.perform(post(ROOT_URL).header("Authorization", bearerToken("USER"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"reservationId": 1, "amount": 350.00, "currency": "BRL", "paymentMethod": "CREDIT_CARD"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        ConsumerRecord<String, String> message = consume("payment-confirmation-topic");
        assertThat(message.value()).contains("ana@example.com", "CREDIT_CARD");
        assertThat(new String(message.headers().lastHeader("__TypeId__").value())).isEqualTo("paymentKafka");
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({"USER, 404", "SERVICE, 403"})
    @DisplayName("reservationPayment is denied to other users and to services")
    void reservationPayment_IsDenied_WhenCallerIsNotTheOwner(String role, int status) throws Exception {
        mockClients();

        mockMvc.perform(post(ROOT_URL).header("Authorization", bearerToken(UUID.randomUUID(), role))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"reservationId": 1, "amount": 350.00, "currency": "BRL", "paymentMethod": "CREDIT_CARD"}
                                """))
                .andExpect(status().is(status));
    }

    @Test
    @DisplayName("refundPayment is allowed once to the owner and answers 404 to other users")
    void refundPayment_RefundsOnce_WhenUserIsOwner() throws Exception {
        mockClients();
        Long id = repository.save(Payment.builder().reservationId(1L).userId(USER_ID).amount(BigDecimal.TEN).currency("BRL")
                .paymentDate(LocalDateTime.now()).paymentMethod(PaymentMethod.CREDIT_CARD).status(PaymentStatus.COMPLETED).build()).getId();

        refund(id, UUID.randomUUID(), 404);
        refund(id, USER_ID, 200);
        refund(id, USER_ID, 400);
    }

    private void refund(Long id, UUID userId, int status) throws Exception {
        mockMvc.perform(post(ROOT_URL + "/refund").header("Authorization", bearerToken(userId, "USER"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"paymentId": %d, "reservationId": 1}
                                """.formatted(id)))
                .andExpect(status().is(status));
    }

    private void mockClients(){
        LocalDate checkIn = LocalDate.now().plusDays(10);
        when(reservationClient.findReservationById(1L)).thenReturn(Optional.of(
                new ReservationResponseDTO(1L, 1L, 1L, USER_ID, checkIn, checkIn.plusDays(2), null, null, ReservationStatus.PENDING,
                        new GuestResponseDTO("Ana", "Silva", "ana@example.com"))));
        when(hotelClient.findHotelById(1L)).thenReturn(Optional.of(new HotelResponseDTO(1L, "Hotel", null,
                null, "Brasil", "GO", "Goiania", null, HotelStatus.ACTIVE, HotelCategory.FIVE_STAR)));
        when(roomClient.findRoomById(1L)).thenReturn(Optional.of(
                new RoomResponseDTO(1L, 101, 1L, 2, RoomType.DOUBLE, RoomStatus.RESERVED)));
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
