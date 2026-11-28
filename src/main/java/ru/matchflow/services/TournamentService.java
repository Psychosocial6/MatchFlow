package ru.matchflow.services;

import jakarta.persistence.EntityManager;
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
import ru.matchflow.validators.TournamentManagementValidator;
import ru.matchflow.utils.TournamentMapper;

@Service
@RequiredArgsConstructor
public class TournamentService {
    private final TournamentRepository tournamentRepository;
    private final SportRepository sportRepository;
    private final UserRepository userRepository;
    private final ApplicationRepository applicationRepository;
    private final TournamentMapper tournamentMapper;
    private final TournamentManagementValidator validator;
    private final EntityManager entityManager;

    @Transactional
    public TournamentResponse createTournament(int userId, TournamentRequest request) {
        validator.validateDates(request);
        Tournament tournament = new Tournament(
                userRepository.findById(userId).orElseThrow(() -> new UserNotFoundException("User not found")),
                resolveSport(request.sportId()), request.title().trim(), request.regulations().trim(),
                request.participationType(), request.format(), request.regStartDate(), request.regEndDate(),
                request.startDate(), request.endDate(), request.maxParticipants());
        tournament.setStatus(Tournament.Status.DRAFT);
        return response(tournamentRepository.save(tournament), userId);
    }

    @Transactional(readOnly = true)
    public TournamentResponse getTournamentById(int userId, Integer id) {
        return response(resolveTournament(id, false), userId);
    }

    @Transactional(readOnly = true)
    public PageResponse<TournamentResponse> getTournaments(int userId, Tournament.Status status,
                                                          boolean mine, int page, int size) {
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id"));
        Page<Tournament> tournaments;
        if (mine) {
            tournaments = status == null ? tournamentRepository.findAllByAdminId(userId, pageable)
                    : tournamentRepository.findAllByAdminIdAndStatus(userId, status, pageable);
        } else {
            tournaments = status == null ? tournamentRepository.findAll(pageable)
                    : tournamentRepository.findAllByStatus(status, pageable);
        }
        return PageResponse.from(tournaments.map(tournament -> response(tournament, userId)));
    }

    @Transactional
    public TournamentResponse updateTournament(int userId, Integer tournamentId, TournamentRequest request) {
        Tournament tournament = resolveTournament(tournamentId, true);
        validator.validateEditable(userId, tournament);
        validator.validateDates(request);
        boolean hasApplications = applicationRepository.existsByTournamentId(tournamentId);
        validator.validateParticipationSettings(tournament, request, hasApplications);
        long approved = applicationRepository.countByTournamentIdAndStatus(tournamentId, Application.Status.APPROVED);
        validator.validateCapacity(request.maxParticipants(), approved);
        tournament.setSport(resolveSport(request.sportId()));
        tournament.setTitle(request.title().trim());
        tournament.setRegulations(request.regulations().trim());
        tournament.setParticipationType(request.participationType());
        tournament.setFormat(request.format());
        tournament.setRegStartDate(request.regStartDate());
        tournament.setRegEndDate(request.regEndDate());
        tournament.setStartDate(request.startDate());
        tournament.setEndDate(request.endDate());
        tournament.setMaxParticipants(request.maxParticipants());
        return response(tournamentRepository.save(tournament), userId);
    }

    @Transactional
    public void deleteTournament(int userId, Integer tournamentId) {
        Tournament tournament = resolveTournament(tournamentId, true);
        validator.validateEditable(userId, tournament);
        tournamentRepository.delete(tournament);
        tournamentRepository.flush();
    }

    @Transactional
    public TournamentResponse updateStatus(int userId, Integer tournamentId, UpdateStatusRequest request) {
        Tournament tournament = resolveTournament(tournamentId, true);
        validator.validateOwner(userId, tournament);
        tournamentRepository.setTournamentStatus(tournamentId, request.status().name());
        entityManager.refresh(tournament);
        return response(tournament, userId);
    }

    private Tournament resolveTournament(Integer id, boolean forUpdate) {
        return (forUpdate ? tournamentRepository.findForUpdate(id) : tournamentRepository.findById(id))
                .orElseThrow(() -> new TournamentNotFoundException("Tournament not found"));
    }

    private Sport resolveSport(Integer id) {
        return sportRepository.findById(id).orElseThrow(() -> new SportNotFoundException("Sport not found"));
    }

    private TournamentResponse response(Tournament tournament, int userId) {
        long total = applicationRepository.countByTournamentId(tournament.getId());
        long approved = applicationRepository.countByTournamentIdAndStatus(tournament.getId(), Application.Status.APPROVED);
        return tournamentMapper.fromEntity(tournament, userId, total, approved);
    }
}
