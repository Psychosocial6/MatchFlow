package ru.matchflow.controllers;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import ru.matchflow.dto.*;
import ru.matchflow.entities.*;
import ru.matchflow.services.ApplicationService;
import ru.matchflow.services.TournamentService;
import java.time.Clock;
import java.util.Map;
import static ru.matchflow.security.CurrentUser.id;

@RestController
@RequestMapping("/api/tournaments")
@RequiredArgsConstructor
@Validated
public class TournamentController {
    private final TournamentService tournamentService;
    private final ApplicationService applicationService;
    private final Clock tournamentClock;

    @PostMapping
    public ResponseEntity<TournamentResponse> createTournament(@AuthenticationPrincipal Jwt principal,
                                                              @Valid @RequestBody TournamentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(tournamentService.createTournament(id(principal), request));
    }

    @GetMapping
    public PageResponse<TournamentResponse> getTournaments(@AuthenticationPrincipal Jwt principal,
            @RequestParam(required = false) Tournament.Status status,
            @RequestParam(defaultValue = "false") boolean mine,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        if (mine && principal == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        return tournamentService.getTournaments(viewer(principal), status, mine, page, size);
    }

    @GetMapping("/options")
    public Map<String, String> options() {
        return Map.of("timeZone", tournamentClock.getZone().getId());
    }

    @GetMapping("/{tournamentId}")
    public TournamentResponse getById(@AuthenticationPrincipal Jwt principal,
                                     @Positive @PathVariable Integer tournamentId) {
        return tournamentService.getTournamentById(viewer(principal), tournamentId);
    }

    @PutMapping("/{tournamentId}")
    public TournamentResponse updateTournament(@AuthenticationPrincipal Jwt principal,
            @Positive @PathVariable Integer tournamentId, @Valid @RequestBody TournamentRequest request) {
        return tournamentService.updateTournament(id(principal), tournamentId, request);
    }

    @PatchMapping("/{tournamentId}/status")
    public TournamentResponse updateStatus(@AuthenticationPrincipal Jwt principal,
            @Positive @PathVariable Integer tournamentId, @Valid @RequestBody UpdateStatusRequest request) {
        return tournamentService.updateStatus(id(principal), tournamentId, request);
    }

    @DeleteMapping("/{tournamentId}")
    public ResponseEntity<Void> deleteTournament(@AuthenticationPrincipal Jwt principal,
                                                @Positive @PathVariable Integer tournamentId) {
        tournamentService.deleteTournament(id(principal), tournamentId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{tournamentId}/applications")
    public PageResponse<ApplicationResponse> applications(@AuthenticationPrincipal Jwt principal,
            @Positive @PathVariable Integer tournamentId,
            @RequestParam(required = false) Application.Status status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return applicationService.getApplications(id(principal), tournamentId, status, page, size);
    }

    @GetMapping("/{tournamentId}/applications/mine")
    public PageResponse<ApplicationResponse> ownApplications(@AuthenticationPrincipal Jwt principal,
            @Positive @PathVariable Integer tournamentId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return applicationService.getOwnApplications(id(principal), tournamentId, page, size);
    }

    @GetMapping("/{tournamentId}/participants")
    public PageResponse<ApplicationResponse> participants(@AuthenticationPrincipal Jwt principal,
            @Positive @PathVariable Integer tournamentId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return applicationService.getParticipants(viewer(principal), tournamentId, page, size);
    }

    private static int viewer(Jwt principal) {
        return principal == null ? 0 : id(principal);
    }
}
