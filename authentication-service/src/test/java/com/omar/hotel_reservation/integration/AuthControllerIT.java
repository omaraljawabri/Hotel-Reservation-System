package com.omar.hotel_reservation.integration;

import com.omar.hotel_reservation.repositories.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AuthControllerIT extends AbstractIntegrationTest {

    private static final String ROOT_URL = "/api/v1/auth";
    private static final String LOGIN = """
            {"email": "ana@example.com", "password": "password"}
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Test
    @DisplayName("login only returns a token after the account is verified")
    void login_ReturnsToken_WhenAccountIsVerified() throws Exception {
        mockMvc.perform(post(ROOT_URL + "/register").contentType(MediaType.APPLICATION_JSON).content("""
                        {"firstName": "Ana", "lastName": "Silva", "email": "ana@example.com", "password": "password", "role": "USER"}
                        """))
                .andExpect(status().isCreated());
        mockMvc.perform(post(ROOT_URL + "/login").contentType(MediaType.APPLICATION_JSON).content(LOGIN))
                .andExpect(status().isBadRequest());

        String code = userRepository.findByEmail("ana@example.com").orElseThrow().getVerificationCode();
        mockMvc.perform(get(ROOT_URL + "/verify").param("code", code))
                .andExpect(status().isOk());

        mockMvc.perform(post(ROOT_URL + "/login").contentType(MediaType.APPLICATION_JSON).content(LOGIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());
    }
}
