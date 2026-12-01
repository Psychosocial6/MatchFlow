package ru.matchflow.services;

import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ru.matchflow.config.EmailVerificationProperties;
import ru.matchflow.dto.PasswordResetRequest;
import ru.matchflow.entities.UserAccount;
import ru.matchflow.events.PasswordResetRequested;
import ru.matchflow.repositories.UserRepository;

@Service
@RequiredArgsConstructor
public class PasswordResetService {
    private final JdbcClient jdbc;
    private final UserRepository users;
    private final EmailVerificationTokenService tokens;
    private final EmailVerificationProperties properties;
    private final PasswordEncoder passwords;
    private final ApplicationEventPublisher events;

    @Transactional
    public void request(String email) {
        UserAccount account = users.findByEmail(email).flatMap(user -> users.findByIdForUpdate(user.getId()))
                .orElse(null);
        if (account == null || account.getEmailVerifiedAt() == null || account.getPasswordHash() == null) {
            return;
        }
        long ttl = properties.tokenTtl().toSeconds();
        boolean justSent = jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM password_reset_tokens WHERE user_id = :user
                    AND expires_at > LOCALTIMESTAMP + (:remaining * interval '1 second'))
                """)
                .param("user", account.getId()).param("remaining", Math.max(0, ttl - properties.resendInterval().toSeconds()))
                .query(Boolean.class).single();
        if (justSent) {
            return;
        }
        deleteTokens(account.getId());
        String token = tokens.generateToken();
        jdbc.sql("""
                INSERT INTO password_reset_tokens(user_id, token, expires_at)
                VALUES (:user, :token, LOCALTIMESTAMP + (:ttl * interval '1 second'))
                """)
                .param("user", account.getId()).param("token", tokens.hashToken(token)).param("ttl", ttl).update();
        events.publishEvent(new PasswordResetRequested(account.getEmail(), token));
    }

    @Transactional
    public void reset(PasswordResetRequest request) {
        AuthService.validatePasswordLength(request.password());
        String hash = tokens.hashToken(request.token());
        int id = jdbc.sql("SELECT user_id FROM password_reset_tokens WHERE token = :hash AND expires_at > LOCALTIMESTAMP")
                .param("hash", hash).query(Integer.class).optional().orElseThrow(PasswordResetService::invalidToken);
        UserAccount account = users.findByIdForUpdate(id).orElseThrow(PasswordResetService::invalidToken);
        if (jdbc.sql("DELETE FROM password_reset_tokens WHERE user_id = :id AND token = :hash AND expires_at > LOCALTIMESTAMP")
                .param("id", id).param("hash", hash).update() != 1) {
            throw invalidToken();
        }
        account.setPasswordHash(passwords.encode(request.password()));
        deleteTokens(id);
    }

    private void deleteTokens(int userId) {
        jdbc.sql("DELETE FROM password_reset_tokens WHERE user_id = :user").param("user", userId).update();
    }

    private static ResponseStatusException invalidToken() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid or expired reset token");
    }
}
