package com.game.chess.Repository;

import com.game.chess.Model.MatchEscrow;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

@Repository
public interface MatchEscrowRepository extends JpaRepository<MatchEscrow, Long> {
    boolean existsByGameIdAndUserId(Long gameId, Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM MatchEscrow e WHERE e.game.id = :gameId ORDER BY e.id")
    List<MatchEscrow> findByGameIdForUpdate(@Param("gameId") Long gameId);
}
