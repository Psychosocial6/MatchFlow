package ru.matchflow.security;

import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

public final class CurrentUser {
    private CurrentUser() {}

    public static int id(Jwt principal) {
        try {
            int userId = Integer.parseInt(principal.getSubject());
            if (userId > 0) return userId;
        } catch (NullPointerException | NumberFormatException ignored) {
        }
        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid account identity");
    }
}
