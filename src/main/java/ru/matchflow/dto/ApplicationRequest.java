package ru.matchflow.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.AssertTrue;

public record ApplicationRequest(
        @Positive
        @NotNull
        Integer tournamentId,
        @Positive
        Integer userId,
        @Positive
        Integer teamId,
        @NotNull
        @AssertTrue(message = "Accept the tournament regulations before applying")
        Boolean regulationsAccepted
) {
}
