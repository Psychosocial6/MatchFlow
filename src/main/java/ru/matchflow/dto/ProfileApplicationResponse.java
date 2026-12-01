package ru.matchflow.dto;

public record ProfileApplicationResponse(int id, int tournamentId, String title, String status, Integer place) {}
