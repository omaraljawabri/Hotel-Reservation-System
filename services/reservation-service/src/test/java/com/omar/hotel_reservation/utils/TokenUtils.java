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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

// Signs tokens with the same claims as Keycloak and publishes the key, so the real security configuration is tested.
// The account is USER, ADMIN or the name of a service, and its permissions come from the realm that Keycloak imports.
// Like there, a permission that is not in the scope of the client is left out of the token
public class TokenUtils {

    public static final UUID USER_ID = UUID.fromString("7c1a5b0e-6a3f-4d52-9f0b-2f8f0c6b1a11");

    public static final String ISSUER = "http://localhost:8081/realms/hotel-reservation";

    public static final String AUDIENCE = "hotel-reservation-api";

    private static final JsonNode REALM = JsonMapper.shared().readTree(Path.of("../../infra/keycloak/hotel-reservation-realm.json").toFile());

    private static final RSAKey KEY = generateKey();

    private static final HttpServer JWK_SET_SERVER = startJwkSetServer();

    public static String jwkSetUri(){
        return "http://localhost:" + JWK_SET_SERVER.getAddress().getPort() + "/certs";
    }

    public static String bearerToken(String account){
        return bearerToken(USER_ID, account);
    }

    public static String bearerToken(UUID userId, String account){
        return bearerToken(userId, account, ISSUER, AUDIENCE);
    }

    public static String bearerToken(UUID userId, String account, String issuer, String audience){
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(issuer)
                .audience(audience)
                .subject(userId.toString())
                .claim("given_name", "Ana")
                .claim("family_name", "Silva")
                .claim("email", "ana@example.com")
                .claim("realm_access", Map.of("roles", findPermissions(account)))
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

    private static List<String> findPermissions(String account){
        for (JsonNode role : REALM.path("roles").path("realm")) {
            if (role.path("name").asString().equals(account)) {
                return inScope("hotel-reservation-swagger", Stream.concat(Stream.of(account), names(role.path("composites").path("realm"))));
            }
        }
        for (JsonNode user : REALM.path("users")) {
            if (user.path("serviceAccountClientId").asString("").equals(account)) {
                return inScope(account, names(user.path("realmRoles")));
            }
        }
        throw new IllegalArgumentException("Account not found in the realm: " + account);
    }

    private static List<String> inScope(String client, Stream<String> permissions){
        List<String> scope = StreamSupport.stream(REALM.path("scopeMappings").spliterator(), false)
                .filter(mapping -> mapping.path("client").asString().equals(client))
                .flatMap(mapping -> names(mapping.path("roles")))
                .toList();
        return permissions.filter(scope::contains).toList();
    }

    private static Stream<String> names(JsonNode node){
        return StreamSupport.stream(node.spliterator(), false).map(JsonNode::asString);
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
