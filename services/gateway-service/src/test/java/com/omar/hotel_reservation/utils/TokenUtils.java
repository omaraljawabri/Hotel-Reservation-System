package com.omar.hotel_reservation.utils;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

// Signs tokens with the same claims as Keycloak and publishes the key, so the real security configuration is tested
public class TokenUtils {

    public static final UUID USER_ID = UUID.fromString("7c1a5b0e-6a3f-4d52-9f0b-2f8f0c6b1a11");

    public static final String ISSUER = "http://localhost:8081/realms/hotel-reservation";

    public static final String AUDIENCE = "hotel-reservation-api";

    private static final RSAKey KEY = generateKey();

    private static final HttpServer JWK_SET_SERVER = startJwkSetServer();

    public static String jwkSetUri(){
        return "http://localhost:" + JWK_SET_SERVER.getAddress().getPort() + "/certs";
    }

    public static String bearerToken(String role){
        return bearerToken(USER_ID, role);
    }

    public static String bearerToken(UUID userId, String role){
        return bearerToken(userId, role, ISSUER, AUDIENCE);
    }

    public static String bearerToken(UUID userId, String role, String issuer, String audience){
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(issuer)
                .audience(audience)
                .subject(userId.toString())
                .claim("given_name", "Ana")
                .claim("family_name", "Silva")
                .claim("email", "ana@example.com")
                .claim("realm_access", Map.of("roles", List.of("offline_access", role)))
                .expirationTime(Date.from(Instant.now().plusSeconds(60)))
                .build();
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(KEY.getKeyID()).build(), claims);
        try {
            jwt.sign(new RSASSASigner(KEY));
        } catch (JOSEException exception) {
            throw new IllegalStateException(exception);
        }
        return "Bearer " + jwt.serialize();
    }

    private static RSAKey generateKey(){
        try {
            return new RSAKeyGenerator(2048).keyID("test").generate();
        } catch (JOSEException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static HttpServer startJwkSetServer(){
        try {
            byte[] jwkSet = new JWKSet(KEY.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            server.createContext("/certs", exchange -> {
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, jwkSet.length);
                exchange.getResponseBody().write(jwkSet);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
