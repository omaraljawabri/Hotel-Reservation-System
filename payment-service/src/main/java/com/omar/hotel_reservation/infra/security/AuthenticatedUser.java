package com.omar.hotel_reservation.infra.security;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.Set;
import java.util.UUID;

public record AuthenticatedUser(
        UUID id,
        String firstName,
        String lastName,
        String email,
        boolean canAccessAll
) {

    private static final Set<String> ROLES_WITH_FULL_ACCESS = Set.of("ROLE_ADMIN", "ROLE_SERVICE");

    public static AuthenticatedUser from(JwtAuthenticationToken authentication) {
        Jwt jwt = authentication.getToken();
        return new AuthenticatedUser(
                UUID.fromString(jwt.getSubject()),
                jwt.getClaimAsString("given_name"),
                jwt.getClaimAsString("family_name"),
                jwt.getClaimAsString("email"),
                authentication.getAuthorities().stream()
                        .anyMatch(authority -> ROLES_WITH_FULL_ACCESS.contains(authority.getAuthority()))
        );
    }

    public boolean canAccess(UUID ownerId) {
        return canAccessAll || id.equals(ownerId);
    }
}
