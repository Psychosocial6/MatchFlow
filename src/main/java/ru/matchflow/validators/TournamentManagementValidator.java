package ru.matchflow.validators;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import ru.matchflow.dto.TournamentRequest;
import ru.matchflow.entities.Tournament;

import java.time.Clock;
import java.time.LocalDateTime;

@RequiredArgsConstructor
@Component
public class TournamentManagementValidator {
    private final Clock tournamentClock;

    public boolean isOrganizer(int userId, Tournament tournament) {
        return tournament.getAdmin().getId().equals(userId);
    }

    public void validateOwner(int userId, Tournament tournament) {
        if (!isOrganizer(userId, tournament)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the tournament organizer can perform this action");
        }
    }

    public boolean isEditable(Tournament tournament) {
        return tournament.getStatus() == Tournament.Status.DRAFT
                || tournament.getStatus() == Tournament.Status.REGISTRATION;
    }

    public void validateEditable(int userId, Tournament tournament) {
        validateOwner(userId, tournament);
        if (!isEditable(tournament)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Tournament can be edited or deleted before it starts");
        }
    }

    public void validateDates(TournamentRequest request) {
        if (!request.regStartDate().isBefore(request.regEndDate())
                || request.regEndDate().isAfter(request.startDate())
                || request.startDate().isAfter(request.endDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Dates must satisfy regStartDate < regEndDate <= startDate <= endDate");
        }
    }

    public void validateParticipationSettings(Tournament tournament, TournamentRequest request,
                                              boolean hasApplications) {
        if (hasApplications && (!tournament.getSport().getId().equals(request.sportId())
                || tournament.getParticipationType() != request.participationType()
                || tournament.getFormat() != request.format())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Discipline, participation type and format cannot change while applications exist");
        }
    }

    public void validateCapacity(int requestedCapacity, long approvedParticipants) {
        if (requestedCapacity < approvedParticipants) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Capacity is below the number of approved participants");
        }
    }

    public boolean registrationOpen(Tournament tournament) {
        LocalDateTime now = LocalDateTime.now(tournamentClock);
        return tournament.getStatus() == Tournament.Status.REGISTRATION
                && !now.isBefore(tournament.getRegStartDate()) && now.isBefore(tournament.getRegEndDate());
    }
}
