package com.omar.hotel_reservation.integration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static com.omar.hotel_reservation.utils.TokenUtils.bearerToken;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class HotelControllerIT extends AbstractIntegrationTest {

    private static final String ROOT_URL = "/api/v1/hotel";
    private static final String HOTEL = """
            {"name": "Hotel", "description": "Sea view", "country": "Brasil", "state": "GO", "city": "Goiania", "status": "ACTIVE"}
            """;

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("createHotel returns 201 and the saved hotel when user is ADMIN")
    void createHotel_ReturnsHotel_WhenUserIsAdmin() throws Exception {
        mockMvc.perform(post(ROOT_URL).header("Authorization", bearerToken("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(HOTEL))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.name").value("Hotel"));
    }

    @Test
    @DisplayName("createHotel returns 403 when user is not ADMIN")
    void createHotel_ReturnsForbidden_WhenUserIsNotAdmin() throws Exception {
        mockMvc.perform(post(ROOT_URL).header("Authorization", bearerToken("USER"))
                        .contentType(MediaType.APPLICATION_JSON).content(HOTEL))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("findHotelById returns a hotel inserted by the migrations")
    void findHotelById_ReturnsHotel_WhenHotelExists() throws Exception {
        mockMvc.perform(get(ROOT_URL + "/1").header("Authorization", bearerToken("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1));
    }

    @Test
    @DisplayName("findHotelById returns 404 when hotel doesn't exist")
    void findHotelById_ReturnsNotFound_WhenHotelDoesntExist() throws Exception {
        mockMvc.perform(get(ROOT_URL + "/999999").header("Authorization", bearerToken("USER")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.httpStatus").value("NOT_FOUND"));
    }

    @Test
    @DisplayName("readiness is public")
    void readiness_ReturnsOk_WhenUserIsNotAuthenticated() throws Exception {
        mockMvc.perform(get("/actuator/health/readiness"))
                .andExpect(status().isOk());
    }
}
