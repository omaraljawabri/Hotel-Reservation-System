package com.omar.hotel_reservation.integration.endpoint;

import java.util.stream.LongStream;
import com.omar.hotel_reservation.application.dto.response.HotelResponseDTO;
import com.omar.hotel_reservation.client.hotel.HotelClient;
import com.omar.hotel_reservation.persistence.repository.RoomRepository;
import com.omar.hotel_reservation.shared.enums.Category;
import com.omar.hotel_reservation.shared.enums.Status;
import com.omar.hotel_reservation.testcontainer.AbstractIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Optional;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static com.omar.hotel_reservation.utils.TokenUtils.bearerToken;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class RoomControllerIT extends AbstractIntegrationTest {

    private static final String ROOT_URL = "/api/v1/room";
    private static final String ROOM = """
            {"roomNumber": 101, "hotelId": 1, "capacity": 2, "type": "DOUBLE", "status": "AVAILABLE",
             "pricePerNight": 175.50, "currency": "BRL"}
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RoomRepository repository;

    @MockitoBean
    private HotelClient hotelClient;

    @Test
    @DisplayName("findRoomsByIds returns the rooms that exist")
    void findRoomsByIds_ReturnsExisting_WhenSomeDontExist() throws Exception {
        mockMvc.perform(get(ROOT_URL + "/batch?ids=1,3,999999").header("Authorization", bearerToken("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", containsInAnyOrder(1, 3)));
    }

    @Test
    @DisplayName("findRoomsByIds returns 400 when there are more than 100 ids or none")
    void findRoomsByIds_ReturnsBadRequest_WhenAmountOfIdsIsInvalid() throws Exception {
        String[] ids = LongStream.rangeClosed(1, 101).mapToObj(String::valueOf).toArray(String[]::new);

        mockMvc.perform(get(ROOT_URL + "/batch").param("ids", ids).header("Authorization", bearerToken("USER")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get(ROOT_URL + "/batch?ids=").header("Authorization", bearerToken("USER")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get(ROOT_URL + "/batch").header("Authorization", bearerToken("USER")))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("createRoom returns 201 when hotel exists and user is ADMIN")
    void createRoom_ReturnsRoom_WhenHotelExists() throws Exception {
        when(hotelClient.findHotelById(1L)).thenReturn(Optional.of(new HotelResponseDTO(1L, "Hotel", null, null,
                "Brasil", "GO", "Goiania", null, Status.ACTIVE, Category.FIVE_STAR)));

        mockMvc.perform(post(ROOT_URL).header("Authorization", bearerToken("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(ROOM))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.roomNumber").value(101))
                .andExpect(jsonPath("$.hotel.name").value("Hotel"))
                .andExpect(jsonPath("$.pricePerNight").value(175.50))
                .andExpect(jsonPath("$.currency").value("BRL"));
    }

    @ParameterizedTest(name = "{0} {1}")
    @CsvSource({"0, BRL", "-10, BRL", "10.999, BRL", "10, R$"})
    @DisplayName("createRoom returns 400 when the price or the currency is invalid")
    void createRoom_ReturnsBadRequest_WhenPriceIsInvalid(String price, String currency) throws Exception {
        mockMvc.perform(post(ROOT_URL).header("Authorization", bearerToken("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ROOM.replace("175.50", price).replace("BRL", currency)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("createRoom returns 404 when hotel doesn't exist")
    void createRoom_ReturnsNotFound_WhenHotelDoesntExist() throws Exception {
        when(hotelClient.findHotelById(1L)).thenReturn(Optional.empty());

        mockMvc.perform(post(ROOT_URL).header("Authorization", bearerToken("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(ROOM))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("createRoom returns 403 when user is not ADMIN")
    void createRoom_ReturnsForbidden_WhenUserIsNotAdmin() throws Exception {
        mockMvc.perform(post(ROOT_URL).header("Authorization", bearerToken("USER"))
                        .contentType(MediaType.APPLICATION_JSON).content(ROOM))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("updateRoom changes only the fields that were sent")
    void updateRoom_ChangesSentFields_WhenUserIsAdmin() throws Exception {
        when(hotelClient.findHotelById(anyLong())).thenReturn(Optional.of(new HotelResponseDTO(1L, "Hotel", null, null,
                "Brasil", "GO", "Goiania", null, Status.ACTIVE, Category.FIVE_STAR)));

        mockMvc.perform(put(ROOT_URL).header("Authorization", bearerToken("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"id": 5, "status": "MAINTENANCE", "pricePerNight": 99.90}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("MAINTENANCE"))
                .andExpect(jsonPath("$.pricePerNight").value(99.90))
                .andExpect(jsonPath("$.currency").value("BRL"))
                .andExpect(jsonPath("$.roomNumber").value(401));
    }

    @Test
    @DisplayName("updateRoom saves the hotel that was sent")
    void updateRoom_SavesHotel_WhenHotelIsSent() throws Exception {
        when(hotelClient.findHotelById(2L)).thenReturn(Optional.of(new HotelResponseDTO(2L, "Other Hotel", null, null,
                "Brasil", "GO", "Goiania", null, Status.ACTIVE, Category.FIVE_STAR)));

        mockMvc.perform(put(ROOT_URL).header("Authorization", bearerToken("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"id": 4, "hotelId": 2}
                                """))
                .andExpect(status().isOk());

        assertThat(repository.findById(4L).orElseThrow().getHotelId()).isEqualTo(2L);
    }

    @Test
    @DisplayName("rooms are denied to an account without room:read")
    void findRoomById_ReturnsForbidden_WhenPermissionIsMissing() throws Exception {
        mockMvc.perform(get(ROOT_URL + "/1").header("Authorization", bearerToken("room-service")))
                .andExpect(status().isForbidden());
        mockMvc.perform(head(ROOT_URL + "/1").header("Authorization", bearerToken("room-service")))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {"USER", "payment-service"})
    @DisplayName("updateRoom returns 403 when caller is not ADMIN")
    void updateRoom_ReturnsForbidden_WhenCallerIsNotAdmin(String role) throws Exception {
        mockMvc.perform(put(ROOT_URL).header("Authorization", bearerToken(role))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"id": 5, "status": "AVAILABLE"}
                                """))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest(name = "room {0} -> {1}, {2}")
    @CsvSource({"1, AVAILABLE, 150.00", "2, AVAILABLE, 350.00", "3, AVAILABLE, 220.00", "4, MAINTENANCE, 220.00"})
    @DisplayName("migrations give a price to the rooms and remove the occupancy status")
    void findRoomById_ReturnsPriceAndStatus_WhenRoomIsOld(Long id, String status, double price) throws Exception {
        mockMvc.perform(get(ROOT_URL + "/" + id).header("Authorization", bearerToken("payment-service")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.pricePerNight").value(price))
                .andExpect(jsonPath("$.currency").value("BRL"));
    }

    @Test
    @DisplayName("findRoomById returns a room inserted by the migrations")
    void findRoomById_ReturnsRoom_WhenRoomExists() throws Exception {
        mockMvc.perform(get(ROOT_URL + "/1").header("Authorization", bearerToken("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1));
    }
}
