package com.omar.hotel_reservation.integration;

import com.omar.hotel_reservation.clients.HotelClient;
import com.omar.hotel_reservation.clients.ReservationClient;
import com.omar.hotel_reservation.clients.RoomClient;
import com.omar.hotel_reservation.clients.UserClient;
import com.omar.hotel_reservation.dtos.response.*;
import com.omar.hotel_reservation.services.SystemTokenService;
import com.omar.hotel_reservation.utils.*;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static com.omar.hotel_reservation.utils.TokenUtils.bearerToken;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;

class PaymentControllerIT extends AbstractIntegrationTest {

    private static final String ROOT_URL = "/api/v1/payment";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ReservationClient reservationClient;

    @MockitoBean
    private UserClient userClient;

    @MockitoBean
    private HotelClient hotelClient;

    @MockitoBean
    private RoomClient roomClient;

    @MockitoBean
    private SystemTokenService systemTokenService;

    @Test
    @DisplayName("reservationPayment saves the payment and publishes the confirmation topic")
    void reservationPayment_PublishesTopic_WhenReservationIsPending() throws Exception {
        LocalDate checkIn = LocalDate.now().plusDays(10);
        lenient().when(reservationClient.findReservationById(eq(1L), any())).thenReturn(Optional.of(
                new ReservationResponseDTO(1L, 1L, 1L, 1L, checkIn, checkIn.plusDays(2), null, null, ReservationStatus.PENDING)));
        lenient().when(userClient.findUserById(eq(1L), any())).thenReturn(Optional.of(
                new UserResponseDTO(1L, "Ana", "Silva", "ana@example.com", UserRole.USER, true)));
        lenient().when(hotelClient.findHotelById(eq(1L), any())).thenReturn(Optional.of(new HotelResponseDTO(1L, "Hotel", null,
                null, "Brasil", "GO", "Goiania", null, HotelStatus.ACTIVE, HotelCategory.FIVE_STAR)));
        lenient().when(roomClient.findRoomById(eq(1L), any())).thenReturn(Optional.of(
                new RoomResponseDTO(1L, 101, 1L, 2, RoomType.DOUBLE, RoomStatus.RESERVED)));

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
