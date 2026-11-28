package ru.matchflow.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import ru.matchflow.dto.TeamRequest;
import ru.matchflow.dto.TeamResponse;
import ru.matchflow.services.TeamService;
import java.util.List;
import static ru.matchflow.security.CurrentUser.id;

@Validated
@RestController
@RequestMapping("/api/teams")
@RequiredArgsConstructor
public class TeamController {
    private final TeamService teamService;

    @GetMapping("/mine")
    public List<TeamResponse> myTeams(@AuthenticationPrincipal Jwt principal) {
        return teamService.getCaptainTeams(id(principal));
    }

    @PostMapping
    public ResponseEntity<TeamResponse> createTeam(@AuthenticationPrincipal Jwt principal,
                                                  @Valid @RequestBody TeamRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(teamService.createTeam(id(principal), request));
    }
}