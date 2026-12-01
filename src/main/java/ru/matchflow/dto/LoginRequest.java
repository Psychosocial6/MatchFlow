package ru.matchflow.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import org.hibernate.validator.constraints.CodePointLength;

public record LoginRequest(
        @CodePointLength(max = 255) String username,
        @Email @CodePointLength(max = 255) String email,

        @NotEmpty
        @Size(max = 72)
        String password
) {
}
