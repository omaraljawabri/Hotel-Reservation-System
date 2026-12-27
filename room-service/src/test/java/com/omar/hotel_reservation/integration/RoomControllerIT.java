package com.omar.hotel_reservation.integration;

import com.omar.hotel_reservation.clients.HotelClient;
import com.omar.hotel_reservation.dtos.response.HotelResponseDTO;
import com.omar.hotel_reservation.services.SystemTokenService;
import com.omar.hotel_reservation.utils.Category;
import com.omar.hotel_reservation.utils.Status;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Optional;

import static com.omar.hotel_reservation.utils.TokenUtils.bearerToken;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

class RoomControllerIT extends AbstractIntegrationTest {

    private static final String ROOT_URL = "/api/v1/room";
    private static final String ROOM = """
            {"roomNumber": 101, "hotelId": 1, "capacity": 2, "type": "DOUBLE", "status": "AVAILABLE"}
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private HotelClient hotelClient;

    @MockitoBean
    private SystemTokenService systemTokenService;

    @Test
    @DisplayName("createRoom returns 201 when hotel exists and user is ADMIN")
    void createRoom_ReturnsRoom_WhenHotelExists() throws Exception {
        when(hotelClient.findHotelById(eq(1L), any())).thenReturn(Optional.of(new HotelResponseDTO(1L, "Hotel", null, null,
                "Brasil", "GO", "Goiania", null, Status.ACTIVE, Category.FIVE_STAR)));

        mockMvc.perform(post(ROOT_URL).header("Authorization", bearerToken("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(ROOM))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.roomNumber").value(101))
                .andExpect(jsonPath("$.hotel.name").value("Hotel"));
    }

    @Test
    @DisplayName("createRoom returns 404 when hotel doesn't exist")
    void createRoom_ReturnsNotFound_WhenHotelDoesntExist() throws Exception {
        when(hotelClient.findHotelById(eq(1L), any())).thenReturn(Optional.empty());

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
    @DisplayName("findRoomById returns a room inserted by the migrations")
    void findRoomById_ReturnsRoom_WhenRoomExists() throws Exception {
        mockMvc.perform(get(ROOT_URL + "/1").header("Authorization", bearerToken("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1));
    }
}
