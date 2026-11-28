package ru.matchflow.utils;

import org.springframework.stereotype.Component;
import lombok.RequiredArgsConstructor;
import ru.matchflow.dto.TournamentResponse;
import ru.matchflow.entities.Tournament;
import ru.matchflow.validators.TournamentManagementValidator;

@Component
@RequiredArgsConstructor
public class TournamentMapper {
    private final TournamentManagementValidator validator;

    public TournamentResponse fromEntity(Tournament tournament, int viewerId, long applicationCount, long approved) {
        boolean organizer = validator.isOrganizer(viewerId, tournament);
        return new TournamentResponse(
                tournament.getId(),
                tournament.getAdmin().getId(),
                tournament.getSport().getId(),
                tournament.getTitle(),
                tournament.getRegulations(),
                tournament.getParticipationType(),
                tournament.getFormat(),
                tournament.getStatus(),
                tournament.getRegStartDate(),
                tournament.getRegEndDate(),
                tournament.getStartDate(),
                tournament.getEndDate(),
                tournament.getMaxParticipants(),
                tournament.getSport().getName(),
                tournament.getAdmin().getUsername(),
                applicationCount,
                approved,
                organizer,
                organizer && validator.isEditable(tournament),
                validator.registrationOpen(tournament) && approved < tournament.getMaxParticipants()
        );
    }
}
