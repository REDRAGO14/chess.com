package com.game.chess.DTO;

import com.game.chess.Model.DepositStatus;
import com.game.chess.Model.ManualDeposit;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record ManualDepositAdminResponse(
        Long id,
        Long userId,
        String userName,
        BigDecimal amount,
        String bankReference,
        String paymentProvider,
        String externalReference,
        DepositStatus status,
        String verificationStatus,
        String verificationMessage,
        String adminNote,
        Long reviewedBy,
        LocalDateTime createdAt,
        LocalDateTime reviewedAt
) {
    public static ManualDepositAdminResponse from(ManualDeposit deposit) {
        return new ManualDepositAdminResponse(deposit.getId(), deposit.getUser().getId(),
                deposit.getUser().getUserName(), deposit.getAmount(), deposit.getBankReference(),
                deposit.getPaymentProvider(), deposit.getExternalReference(), deposit.getStatus(),
                deposit.getVerificationStatus(), deposit.getVerificationMessage(), deposit.getAdminNote(),
                deposit.getReviewedBy(),
                deposit.getCreatedAt(), deposit.getReviewedAt());
    }
}
