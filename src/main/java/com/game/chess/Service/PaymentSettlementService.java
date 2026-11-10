package com.game.chess.Service;

import com.game.chess.Exception.PaymentNotFoundException;
import com.game.chess.Model.PaymentMethod;
import com.game.chess.Model.PaymentStatus;
import com.game.chess.Model.PaymentTransaction;
import com.game.chess.Repository.PaymentTransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Service
@RequiredArgsConstructor
public class PaymentSettlementService {

    private final PaymentTransactionRepository paymentRepository;
    private final WalletService walletService;

    @Transactional
    public void settle(
            String txRef,
            BigDecimal paidAmount,
            String paidCurrency
    ) {

        // Lock the transaction to prevent duplicate settlement.
        PaymentTransaction tx = paymentRepository.findByTxRefForUpdate(txRef)
                .orElseThrow(() ->
                        new PaymentNotFoundException("Unknown payment " + txRef)
                );

        // Never settle an already processed transaction.
        if (tx.getStatus() != PaymentStatus.PENDING) {
            return;
        }

        // Validate payment amount.
        boolean amountOk = paidAmount != null
                && paidAmount.compareTo(tx.getAmount()) == 0;

        // Preserve the existing Chapa currency behavior.
        boolean currencyOk = paidCurrency == null
                || paidCurrency.equalsIgnoreCase(tx.getCurrency());

        if (!amountOk || !currencyOk) {
            tx.setStatus(PaymentStatus.FAILED);
            paymentRepository.save(tx);
            return;
        }

        // Determine which payment provider initiated the transaction.
        PaymentMethod method = tx.getPaymentMethod();

        String paymentReference;

        if (method == PaymentMethod.LINKS) {
            paymentReference = "LINKS:" + txRef;
        } else {
            paymentReference = "CHAPA:" + txRef;
        }

        // Credit the wallet.
        walletService.credit(
                tx.getUser().getId(),
                tx.getAmount(),
                paymentReference
        );

        // Mark transaction successful.
        tx.setStatus(PaymentStatus.SUCCESS);

        paymentRepository.save(tx);
    }
}