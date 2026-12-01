package ru.matchflow.controllers;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import ru.matchflow.dto.*;
import ru.matchflow.services.TournamentMatchService;

import java.util.List;

import static ru.matchflow.security.CurrentUser.id;

@RestController
@RequestMapping("/api/tournaments/{tournamentId}")
@RequiredArgsConstructor
public class TournamentMatchController {
    private final TournamentMatchService matches;

    @GetMapping("/matches")
    public List<MatchResponse> matches(@PathVariable @Positive int tournamentId) {
        return matches.list(tournamentId);
    }

    @GetMapping("/results")
    public List<StandingResponse> results(@PathVariable @Positive int tournamentId) {
        return matches.standings(tournamentId);
    }

    @PutMapping("/matches/first-round")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reseed(@AuthenticationPrincipal Jwt principal, @PathVariable @Positive int tournamentId,
                       @Valid @RequestBody FirstRoundRequest request) {
        matches.reseed(id(principal), tournamentId, request);
    }

    @PutMapping("/matches/{matchId}/score")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void score(@AuthenticationPrincipal Jwt principal, @PathVariable @Positive int tournamentId,
                      @PathVariable @Positive int matchId, @Valid @RequestBody MatchScoreRequest request) {
        matches.score(id(principal), tournamentId, matchId, request);
    }

    @PostMapping("/matches/{matchId}/technical-loss")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void technicalLoss(@AuthenticationPrincipal Jwt principal, @PathVariable @Positive int tournamentId,
                              @PathVariable @Positive int matchId, @Valid @RequestBody TechnicalLossRequest request) {
        matches.technicalLoss(id(principal), tournamentId, matchId, request);
    }

    @PutMapping("/matches/{matchId}/faceit")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void linkFaceit(@AuthenticationPrincipal Jwt principal, @PathVariable @Positive int tournamentId,
                           @PathVariable @Positive int matchId, @Valid @RequestBody FaceitMatchRequest request) {
        matches.linkFaceit(id(principal), tournamentId, matchId, request);
    }
}
