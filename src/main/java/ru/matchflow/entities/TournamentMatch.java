package ru.matchflow.entities;

import java.time.LocalDateTime;

public record TournamentMatch(int id, Integer first, Integer second, Integer winner, Integer score1, Integer score2,
                              String stage, int round, Status status, LocalDateTime startDate, Integer winnerNextId,
                              String faceitId, Integer faceitFaction1Slot, boolean bye) {
    public enum Status { SCHEDULED, LIVE, FINISHED, CANCELLED }

    public boolean hasBothParticipants() {
        return first != null && second != null;
    }
}
