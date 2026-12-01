package ru.matchflow.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record FaceitMatchRequest(@NotNull @Pattern(regexp = "[A-Za-z0-9_-]{1,128}") String matchId,
                                 @NotNull @Min(1) @Max(2) Integer faction1Slot) {
}
