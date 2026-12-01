package ru.matchflow.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record MatchScoreRequest(@NotNull @PositiveOrZero Integer score1, @NotNull @PositiveOrZero Integer score2,
                                boolean finished) {
}
