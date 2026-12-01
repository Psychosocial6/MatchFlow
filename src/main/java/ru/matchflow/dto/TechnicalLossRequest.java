package ru.matchflow.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record TechnicalLossRequest(@NotNull @Min(1) @Max(2) Integer loserSlot,
                                   @NotBlank @Size(max = 2000) String reason) {
}
