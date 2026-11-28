package ru.matchflow.controllers;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import ru.matchflow.dto.ApplicationRequest;
import ru.matchflow.dto.ApplicationResponse;
import ru.matchflow.services.ApplicationService;
import static ru.matchflow.security.CurrentUser.id;

@Validated
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/applications")
public class ApplicationController {
    private final ApplicationService applicationService;

    @GetMapping("/{applicationId}")
    public ApplicationResponse getApplicationById(@AuthenticationPrincipal Jwt principal,
                                                  @Positive @PathVariable Integer applicationId) {
        return applicationService.getApplicationById(id(principal), applicationId);
    }

    @PostMapping
    public ResponseEntity<ApplicationResponse> createApplication(@AuthenticationPrincipal Jwt principal,
                                                                 @Valid @RequestBody ApplicationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(applicationService.createApplication(id(principal), request));
    }

    @PostMapping("/{applicationId}/approve")
    public ResponseEntity<Void> approveApplication(@AuthenticationPrincipal Jwt principal,
                                                   @Positive @PathVariable Integer applicationId) {
        applicationService.approveApplication(id(principal), applicationId);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/{applicationId}/reject")
    public ResponseEntity<Void> rejectApplication(@AuthenticationPrincipal Jwt principal,
                                                  @Positive @PathVariable Integer applicationId) {
        applicationService.rejectApplication(id(principal), applicationId);
        return ResponseEntity.ok().build();
    }

    @DeleteMapping("/{applicationId}")
    public ResponseEntity<Void> deleteApplication(@AuthenticationPrincipal Jwt principal,
                                                  @Positive @PathVariable Integer applicationId) {
        applicationService.deleteApplication(applicationId, id(principal));
        return ResponseEntity.noContent().build();
    }
}