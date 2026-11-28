package ru.matchflow.utils;

import org.springframework.stereotype.Component;
import lombok.RequiredArgsConstructor;
import ru.matchflow.dto.ApplicationResponse;
import ru.matchflow.entities.Application;
import ru.matchflow.validators.ApplicationValidator;

@Component
@RequiredArgsConstructor
public class ApplicationMapper {
    private final ApplicationValidator validator;

    public ApplicationResponse fromEntity(Application application, int viewerId) {
        var participant = application.getParticipant();
        var team = application.getTeam();
        return new ApplicationResponse(
                application.getId(),
                application.getTournament().getId(),
                participant == null ? null : participant.getId(),
                team == null ? null : team.getId(),
                application.getStatus(),
                application.getCreationDate(),
                participant == null ? null : participant.getUsername(),
                team == null ? null : team.getName(),
                team == null ? null : team.getTag(),
                validator.canWithdraw(viewerId, application)
        );
    }
}
