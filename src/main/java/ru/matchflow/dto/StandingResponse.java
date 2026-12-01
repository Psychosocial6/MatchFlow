package ru.matchflow.dto;

public record StandingResponse(int place, int participantId, String name, int wins, int draws, int losses, int points) {
}
