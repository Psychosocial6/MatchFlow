package ru.matchflow.dto;

import ru.matchflow.entities.TournamentMatch;

public record MatchResponse(TournamentMatch match, String firstName, String secondName, String winnerName,
                            String technicalReason) {
}
