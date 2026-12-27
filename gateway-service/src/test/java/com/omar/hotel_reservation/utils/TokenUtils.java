package com.omar.hotel_reservation.utils;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;

import java.time.Instant;

public class TokenUtils {

    public static final String SECRET = "segredo-usado-somente-nos-testes";

    public static String bearerToken(String role){
        return "Bearer " + JWT.create()
                .withIssuer("hotel-reservation-system")
                .withSubject("user@example.com")
                .withClaim("role", role)
                .withExpiresAt(Instant.now().plusSeconds(60))
                .sign(Algorithm.HMAC256(SECRET));
    }
}
