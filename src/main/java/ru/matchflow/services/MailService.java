package ru.matchflow.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.util.UriComponentsBuilder;
import ru.matchflow.config.EmailVerificationProperties;
import ru.matchflow.events.EmailVerificationRequested;
import ru.matchflow.events.PasswordResetRequested;

@Slf4j
@Service
@RequiredArgsConstructor
public class MailService {
    private final JavaMailSender mailSender;
    private final EmailVerificationProperties properties;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void sendVerification(EmailVerificationRequested event) {
        String link = UriComponentsBuilder.fromUri(properties.verificationUrl())
                .queryParam("token", event.token())
                .build(true)
                .toUriString();

        send(event.email(), "Confirm your MatchFlow email", "Confirm your email address:\n" + link);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void sendPasswordReset(PasswordResetRequested event) {
        String link = UriComponentsBuilder.fromUri(properties.passwordResetUrl())
                .queryParam("resetToken", event.token())
                .build(true)
                .toUriString();
        send(event.email(), "Reset your MatchFlow password", "Choose a new password:\n" + link);
    }

    private void send(String email, String subject, String body) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(properties.from());
        message.setTo(email);
        message.setSubject(subject);
        message.setText(body);

        try {
            mailSender.send(message);
        } catch (MailException failure) {
            log.warn("Could not send the account email ({})", failure.getClass().getSimpleName());
        }
    }
}
