package com.omar.hotel_reservation.infra.security;

import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.Set;
import java.util.UUID;

public record AuthenticatedUser(
        UUID id,
        String firstName,
        String lastName,
        String email,
        Set<String> permissions
) {

    public static AuthenticatedUser from(JwtAuthenticationToken authentication) {
        Jwt jwt = authentication.getToken();
        return new AuthenticatedUser(
                UUID.fromString(jwt.getSubject()),
                jwt.getClaimAsString("given_name"),
                jwt.getClaimAsString("family_name"),
                jwt.getClaimAsString("email"),
                AuthorityUtils.authorityListToSet(authentication.getAuthorities())
        );
    }

    // The permission allows the access to what belongs to other users, like reservation:read-all
    public boolean canAccess(UUID ownerId, String permissionForAll) {
        return id.equals(ownerId) || permissions.contains(permissionForAll);
    }
}
