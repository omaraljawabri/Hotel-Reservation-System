package com.omar.hotel_reservation.integration.endpoint;

import java.util.stream.LongStream;
import com.omar.hotel_reservation.testcontainer.AbstractIntegrationTest;
import com.omar.hotel_reservation.utils.TokenUtils;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.greaterThan;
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

    @ParameterizedTest
    @ValueSource(longs = {11, 15})
    @DisplayName("hotels used by the rooms of the migrations exist, and a new hotel gets the next id")
    void createHotel_ReturnsNextId_WhenMigrationsInsertedIds(Long id) throws Exception {
        mockMvc.perform(get(ROOT_URL + "/" + id).header("Authorization", bearerToken("USER")))
                .andExpect(status().isOk());
        mockMvc.perform(post(ROOT_URL).header("Authorization", bearerToken("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(HOTEL))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id", greaterThan(15)));
    }

    @Test
    @DisplayName("findHotelsByIds returns the hotels that exist")
    void findHotelsByIds_ReturnsExisting_WhenSomeDontExist() throws Exception {
        mockMvc.perform(get(ROOT_URL + "/batch?ids=1,3,999999").header("Authorization", bearerToken("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", containsInAnyOrder(1, 3)));
    }

    @Test
    @DisplayName("findHotelsByIds returns 400 when there are more than 100 ids or none")
    void findHotelsByIds_ReturnsBadRequest_WhenAmountOfIdsIsInvalid() throws Exception {
        String[] ids = LongStream.rangeClosed(1, 101).mapToObj(String::valueOf).toArray(String[]::new);

        mockMvc.perform(get(ROOT_URL + "/batch").param("ids", ids).header("Authorization", bearerToken("USER")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get(ROOT_URL + "/batch?ids=").header("Authorization", bearerToken("USER")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get(ROOT_URL + "/batch").header("Authorization", bearerToken("USER")))
                .andExpect(status().isBadRequest());
    }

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

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({"USER, 403", "payment-service, 403", "ADMIN, 200"})
    @DisplayName("updateHotel is allowed only to ADMIN")
    void updateHotel_UpdatesHotel_WhenUserIsAdmin(String role, int status) throws Exception {
        mockMvc.perform(put(ROOT_URL).header("Authorization", bearerToken(role))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"id": 2, "name": "Updated"}
                                """))
                .andExpect(status().is(status));
    }

    @Test
    @DisplayName("createHotel returns 401 when token is missing, from another issuer or for another audience")
    void createHotel_ReturnsUnauthorized_WhenTokenIsNotValid() throws Exception {
        mockMvc.perform(post(ROOT_URL).contentType(MediaType.APPLICATION_JSON).content(HOTEL))
                .andExpect(status().isUnauthorized());
        for (String token : List.of(
                bearerToken(TokenUtils.USER_ID, "ADMIN", "http://localhost:8081/realms/master", TokenUtils.AUDIENCE),
                bearerToken(TokenUtils.USER_ID, "ADMIN", TokenUtils.ISSUER, "account"))) {
            mockMvc.perform(post(ROOT_URL).header("Authorization", token)
                            .contentType(MediaType.APPLICATION_JSON).content(HOTEL))
                    .andExpect(status().isUnauthorized());
        }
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
