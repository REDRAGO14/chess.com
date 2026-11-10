package com.game.chess.Repository;

import com.game.chess.Model.DepositStatus;
import com.game.chess.Model.ManualDeposit;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ManualDepositRepository
        extends JpaRepository<ManualDeposit, Long> {

    List<ManualDeposit> findByStatus(DepositStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT d FROM ManualDeposit d WHERE d.id = :id")
    Optional<ManualDeposit> findByIdForUpdate(
            @Param("id") Long id
    );

    boolean existsByPaymentProviderAndExternalReference(
            String paymentProvider,
            String externalReference
    );

    boolean existsByPaymentProviderAndExternalReferenceAndIdNot(
            String paymentProvider,
            String externalReference,
            Long id
    );
}