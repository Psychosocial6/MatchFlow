package ru.matchflow.services;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.matchflow.dto.*;
import ru.matchflow.entities.*;
import ru.matchflow.exceptions.custom.*;
import ru.matchflow.repositories.*;
import ru.matchflow.utils.ApplicationMapper;
import ru.matchflow.validators.ApplicationValidator;
import ru.matchflow.validators.TournamentManagementValidator;

@RequiredArgsConstructor
@Service
public class ApplicationService {
    private final ApplicationRepository applicationRepository;
    private final TournamentRepository tournamentRepository;
    private final TeamRepository teamRepository;
    private final ApplicationMapper applicationMapper;
    private final TournamentManagementValidator tournamentValidator;
    private final ApplicationValidator applicationValidator;

    @Transactional
    public ApplicationResponse createApplication(int userId, ApplicationRequest request) {
        Tournament tournament = lockTournament(request.tournamentId());
        applicationValidator.validateRegulationsAccepted(request);
        Integer participantId = null;
        Integer teamId = null;
        if (tournament.getParticipationType() == Tournament.ParticipationType.SOLO) {
            applicationValidator.validateSoloSubmission(userId, request);
            participantId = userId;
        } else {
            applicationValidator.validateTeamSubmission(request);
            Team team = teamRepository.findById(request.teamId())
                    .orElseThrow(() -> new TeamNotFoundException("Team not found"));
            applicationValidator.validateCaptain(userId, team);
            teamId = team.getId();
        }
        applicationRepository.registerApplication(tournament.getId(), participantId, teamId);
        Application application = (participantId != null
                ? applicationRepository.findTopByTournamentIdAndParticipantIdOrderByIdDesc(tournament.getId(), participantId)
                : applicationRepository.findTopByTournamentIdAndTeamIdOrderByIdDesc(tournament.getId(), teamId))
                .orElseThrow(() -> new ApplicationNotFoundException("Application not found"));
        return applicationMapper.fromEntity(application, userId);
    }

    @Transactional(readOnly = true)
    public ApplicationResponse getApplicationById(int userId, Integer id) {
        Application application = resolveApplication(id);
        applicationValidator.validateReadable(userId, application);
        return applicationMapper.fromEntity(application, userId);
    }

    @Transactional(readOnly = true)
    public PageResponse<ApplicationResponse> getApplications(int userId, Integer tournamentId,
                                                             Application.Status status, int page, int size) {
        Tournament tournament = resolveTournament(tournamentId);
        tournamentValidator.validateOwner(userId, tournament);
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id"));
        Page<Application> applications = status == null
                ? applicationRepository.findAllByTournamentId(tournamentId, pageable)
                : applicationRepository.findAllByTournamentIdAndStatus(tournamentId, status, pageable);
        return PageResponse.from(applications.map(application -> applicationMapper.fromEntity(application, userId)));
    }

    @Transactional(readOnly = true)
    public PageResponse<ApplicationResponse> getOwnApplications(int userId, Integer tournamentId, int page, int size) {
        resolveTournament(tournamentId);
        return PageResponse.from(applicationRepository.findOwnApplications(tournamentId, userId,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id")))
                .map(application -> applicationMapper.fromEntity(application, userId)));
    }

    @Transactional(readOnly = true)
    public PageResponse<ApplicationResponse> getParticipants(int userId, Integer tournamentId, int page, int size) {
        resolveTournament(tournamentId);
        return PageResponse.from(applicationRepository.findAllByTournamentIdAndStatus(tournamentId,
                Application.Status.APPROVED, PageRequest.of(page, size, Sort.by("id")))
                .map(application -> applicationMapper.fromEntity(application, userId)));
    }

    @Transactional
    public void approveApplication(int userId, Integer id) {
        moderate(userId, id, true);
    }

    @Transactional
    public void rejectApplication(int userId, Integer id) {
        moderate(userId, id, false);
    }

    private void moderate(int userId, Integer id, boolean approve) {
        Tournament tournament = lockTournamentForApplication(id);
        tournamentValidator.validateOwner(userId, tournament);
        applicationRepository.moderateApplication(id, approve);
    }

    @Transactional
    public void deleteApplication(Integer id, int userId) {
        Tournament tournament = lockTournamentForApplication(id);
        Application application = applicationRepository.findForUpdate(id)
                .orElseThrow(() -> new ApplicationNotFoundException("Application not found"));
        applicationValidator.validateWithdrawal(userId, application, tournament);
        applicationRepository.delete(application);
        applicationRepository.flush();
    }

    private Tournament lockTournamentForApplication(Integer id) {
        Integer tournamentId = applicationRepository.findTournamentId(id)
                .orElseThrow(() -> new ApplicationNotFoundException("Application not found"));
        return lockTournament(tournamentId);
    }

    private Tournament lockTournament(Integer id) {
        return tournamentRepository.findForUpdate(id)
                .orElseThrow(() -> new TournamentNotFoundException("Tournament not found"));
    }

    private Tournament resolveTournament(Integer id) {
        return tournamentRepository.findById(id)
                .orElseThrow(() -> new TournamentNotFoundException("Tournament not found"));
    }

    private Application resolveApplication(Integer id) {
        return applicationRepository.findById(id)
                .orElseThrow(() -> new ApplicationNotFoundException("Application not found"));
    }
}
