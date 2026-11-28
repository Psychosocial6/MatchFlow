package ru.matchflow.validators;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import ru.matchflow.dto.TeamRequest;
import ru.matchflow.entities.Team;

@Component
public class TeamValidator {
    public void validateCreation(int userId, TeamRequest request) {
        if (request.captainId() != null && request.captainId() != userId) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can create a team only as its captain");
        }
    }

    public boolean isCaptain(int userId, Team team) {
        return team.getCaptain().getId().equals(userId);
    }
}
