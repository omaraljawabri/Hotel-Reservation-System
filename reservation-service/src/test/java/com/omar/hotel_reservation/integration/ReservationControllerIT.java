package com.omar.hotel_reservation.integration;

import com.omar.hotel_reservation.clients.HotelClient;
import com.omar.hotel_reservation.clients.RoomClient;
import com.omar.hotel_reservation.clients.UserClient;
import com.omar.hotel_reservation.dtos.response.HotelResponseDTO;
import com.omar.hotel_reservation.dtos.response.RoomResponseDTO;
import com.omar.hotel_reservation.dtos.response.UserResponseDTO;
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
import static org.mockito.Mockito.when;

class ReservationControllerIT extends AbstractIntegrationTest {

    private static final String ROOT_URL = "/api/v1/reservation";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserClient userClient;

    @MockitoBean
    private HotelClient hotelClient;

    @MockitoBean
    private RoomClient roomClient;

    @MockitoBean
    private SystemTokenService systemTokenService;

    @Test
    @DisplayName("createReservation returns 201 and publishes the reservation topic")
    void createReservation_PublishesTopic_WhenRoomIsAvailable() throws Exception {
        when(userClient.findUserById(eq(1L), any())).thenReturn(Optional.of(
                new UserResponseDTO(1L, "Ana", "Silva", "ana@example.com", UserRole.USER, true)));
        when(hotelClient.findHotelById(eq(1L), any())).thenReturn(Optional.of(new HotelResponseDTO(1L, "Hotel", null, null,
                "Brasil", "GO", "Goiania", null, HotelStatus.ACTIVE, HotelCategory.FIVE_STAR)));
        when(roomClient.findRoomById(eq(1L), any())).thenReturn(Optional.of(
                new RoomResponseDTO(1L, 101, 1L, 2, RoomType.DOUBLE, RoomStatus.AVAILABLE)));
        LocalDate checkIn = LocalDate.now().plusDays(10);

        mockMvc.perform(post(ROOT_URL).header("Authorization", bearerToken("USER"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"hotelId": 1, "roomId": 1, "userId": 1, "checkInDate": "%s", "checkOutDate": "%s"}
                                """.formatted(checkIn, checkIn.plusDays(2))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"));

        ConsumerRecord<String, String> message = consume("confirm-reservation-topic");
        assertThat(message.value()).contains("ana@example.com", "\"checkInDate\":\"" + checkIn + "\"");
        assertThat(new String(message.headers().lastHeader("__TypeId__").value())).isEqualTo("reservationKafka");
    }

    @Test
    @DisplayName("findReservationById returns a reservation inserted by the migrations")
    void findReservationById_ReturnsReservation_WhenReservationExists() throws Exception {
        mockMvc.perform(get(ROOT_URL + "/1").header("Authorization", bearerToken("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.checkInDate").value("2025-02-01"));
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
