package com.chirag.common.security;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.Map;
import java.util.UUID;

// Who is calling. Built from the login token, never from the request, so a caller cannot
// claim to be somebody else by changing an id in the URL or the body.
//
//   PATIENT   has a patientId.
//   PHARMACY  has a pharmacyId.
//   ADMIN and SERVICE have neither.
public record CurrentUser(UUID userId, Role role, UUID patientId, UUID pharmacyId) {

    // The caller of the request that is being handled right now.
    public static CurrentUser current() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken token) {
            return from(token.getToken());
        }
        throw new AuthenticationCredentialsNotFoundException("Login required");
    }

    public static CurrentUser from(Jwt jwt) {
        return fromClaims(jwt.getClaims());
    }

    // Reads the claims the login put into the token: sub (the user id), role, and patientId or pharmacyId.
    // A token that is signed by us but is missing something is refused, never half-trusted.
    public static CurrentUser fromClaims(Map<String, Object> claims) {
        try {
            UUID userId = UUID.fromString(text(claims, "sub"));
            Role role = Role.valueOf(text(claims, "role"));
            UUID patientId = optionalId(claims, "patientId");
            UUID pharmacyId = optionalId(claims, "pharmacyId");
            if (role == Role.PATIENT && patientId == null) {
                throw new IllegalArgumentException("a PATIENT token needs a patientId");
            }
            if (role == Role.PHARMACY && pharmacyId == null) {
                throw new IllegalArgumentException("a PHARMACY token needs a pharmacyId");
            }
            return new CurrentUser(userId, role, patientId, pharmacyId);
        } catch (IllegalArgumentException ex) {
            throw new AccessDeniedException("The login token is not valid for this service");
        }
    }

    public boolean isPatient() {
        return role == Role.PATIENT;
    }

    public boolean isPharmacy() {
        return role == Role.PHARMACY;
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }

    public boolean isService() {
        return role == Role.SERVICE;
    }

    // True only for a PATIENT login whose own patient id is this one.
    public boolean ownsPatient(UUID id) {
        return role == Role.PATIENT && id != null && id.equals(patientId);
    }

    // True only for a PHARMACY login whose own pharmacy id is this one.
    public boolean ownsPharmacy(UUID id) {
        return role == Role.PHARMACY && id != null && id.equals(pharmacyId);
    }

    // Stops one patient reading another's data by changing an id in the URL.
    public void requireOwnPatient(UUID id) {
        if (!ownsPatient(id)) {
            throw new AccessDeniedException("You can only use your own data");
        }
    }

    private static String text(Map<String, Object> claims, String name) {
        Object value = claims.get(name);
        if (value == null || value.toString().isBlank()) {
            throw new IllegalArgumentException("missing claim " + name);
        }
        return value.toString();
    }

    private static UUID optionalId(Map<String, Object> claims, String name) {
        Object value = claims.get(name);
        if (value == null || value.toString().isBlank()) {
            return null;
        }
        return UUID.fromString(value.toString());
    }
}
