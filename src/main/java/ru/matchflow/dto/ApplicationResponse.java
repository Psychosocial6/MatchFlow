package ru.matchflow.dto;

import ru.matchflow.entities.Application;

import java.time.LocalDateTime;

public record ApplicationResponse(
        Integer id,
        Integer tournamentId,
        Integer userId,
        Integer teamId,
        Application.Status status,
        LocalDateTime creationDate,
        String participantName,
        String teamName,
        String teamTag,
        boolean canWithdraw
) {
}
