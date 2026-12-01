package ru.matchflow.events;

public record PasswordResetRequested(String email, String token) {}
