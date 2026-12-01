package ru.matchflow.validators;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import ru.matchflow.dto.ApplicationRequest;
import ru.matchflow.entities.Application;
import ru.matchflow.entities.Team;
import ru.matchflow.entities.Tournament;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Objects;

@Component
@RequiredArgsConstructor
public class ApplicationValidator {
    private final TournamentManagementValidator tournamentValidator;
    private final TeamValidator teamValidator;
    private final Clock tournamentClock;

    public void validateRegulationsAccepted(ApplicationRequest request) {
        if (!Boolean.TRUE.equals(request.regulationsAccepted())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Accept the tournament regulations before applying");
        }
    }

    public void validateSoloSubmission(int userId, ApplicationRequest request) {
        if (request.teamId() != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This tournament accepts individual applications only");
        }
        if (request.userId() != null && request.userId() != userId) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can apply only for yourself");
        }
    }

    public void validateTeamSubmission(ApplicationRequest request) {
        if (request.teamId() == null || request.userId() != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a team without an individual participant");
        }
    }

    public void validateCaptain(int userId, Team team) {
        if (!teamValidator.isCaptain(userId, team)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the team captain can submit its application");
        }
    }

    public boolean isApplicant(int userId, Application application) {
        return application.getParticipant() != null ? application.getParticipant().getId().equals(userId)
                : application.getTeam() != null && teamValidator.isCaptain(userId, application.getTeam());
    }

    public void validateReadable(int userId, Application application) {
        if (!isApplicant(userId, application)
                && !tournamentValidator.isOrganizer(userId, application.getTournament())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot view another participant's application");
        }
    }

    public boolean withdrawalOpen(Tournament tournament) {
        return tournament.getStatus() == Tournament.Status.REGISTRATION
                && LocalDateTime.now(tournamentClock).isBefore(tournament.getRegEndDate());
    }

    public boolean canWithdraw(int userId, Application application) {
        return isApplicant(userId, application) && withdrawalOpen(application.getTournament());
    }

    public void validateWithdrawal(int userId, Application application, Tournament lockedTournament) {
        if (!Objects.equals(application.getTournament().getId(), lockedTournament.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Application changed; reload and try again");
        }
        if (!isApplicant(userId, application)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the participant or team captain can withdraw");
        }
        if (!withdrawalOpen(lockedTournament)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The withdrawal deadline has passed or the tournament is active");
        }
    }
}
