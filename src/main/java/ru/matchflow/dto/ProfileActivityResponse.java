package ru.matchflow.dto;

import java.util.List;

public record ProfileActivityResponse(long tournamentsPlayed, long tournamentsWon, long tournamentsOrganized,
                                      List<ProfileTeamResponse> teams, List<ProfileApplicationResponse> applications) {}
