package ru.matchflow.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.query.Procedure;
import org.springframework.data.repository.query.Param;
import ru.matchflow.entities.Application;

import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface ApplicationRepository extends JpaRepository<Application, Integer> {
    @Query("select a.tournament.id from Application a where a.id = :id")
    Optional<Integer> findTournamentId(@Param("id") Integer id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Application a where a.id = :id")
    Optional<Application> findForUpdate(@Param("id") Integer id);

    long countByTournamentId(Integer tournamentId);
    long countByTournamentIdAndStatus(Integer tournamentId, Application.Status status);
    boolean existsByTournamentId(Integer tournamentId);
    Page<Application> findAllByTournamentId(Integer tournamentId, Pageable pageable);
    Page<Application> findAllByTournamentIdAndStatus(Integer tournamentId, Application.Status status, Pageable pageable);

    @Query("""
            select a from Application a left join a.participant p left join a.team t
            where a.tournament.id = :tournamentId and (p.id = :userId or t.captain.id = :userId)
            """)
    Page<Application> findOwnApplications(@Param("tournamentId") Integer tournamentId,
                                         @Param("userId") Integer userId, Pageable pageable);

    @Procedure(procedureName = "register_application")
    void registerApplication(
            @Param("p_tid") Integer tournamentId,
            @Param("p_uid") Integer userId,
            @Param("p_tmid") Integer teamId
    );

    @Procedure(procedureName = "moderate_application")
    void moderateApplication(
            @Param("p_app_id") Integer applicationId,
            @Param("p_approve") Boolean approve
    );

    Optional<Application> findTopByTournamentIdAndParticipantIdOrderByIdDesc(Integer tournamentId, Integer userId);
    Optional<Application> findTopByTournamentIdAndTeamIdOrderByIdDesc(Integer tournamentId, Integer teamId);
}
