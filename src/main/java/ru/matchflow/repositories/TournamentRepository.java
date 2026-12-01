package ru.matchflow.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.matchflow.entities.Tournament;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.Optional;

public interface TournamentRepository extends JpaRepository<Tournament, Integer> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Tournament t where t.id = :id")
    Optional<Tournament> findForUpdate(@Param("id") Integer id);

    Page<Tournament> findAllByStatus(Tournament.Status status, Pageable pageable);
    Page<Tournament> findAllByAdminId(Integer adminId, Pageable pageable);
    Page<Tournament> findAllByAdminIdAndStatus(Integer adminId, Tournament.Status status, Pageable pageable);

    @Modifying
    @Query(value = """
    CALL set_tournament_status(
        :id,
        CAST(:status AS enum_status_tournaments)
    )
    """, nativeQuery = true)
    void setTournamentStatus(
            @Param("id") Integer id,
            @Param("status") String status
    );
}
