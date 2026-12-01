package ru.matchflow.dto;

import jakarta.validation.constraints.NotBlank;
import org.hibernate.validator.constraints.CodePointLength;

public record ProfileRequest(@NotBlank @CodePointLength(max = 255) String username,
                             @CodePointLength(max = 255) String avatarUrl) {}
