package com.game.chess.Service;

import com.game.chess.Exception.DepositNotFoundException;
import com.game.chess.Model.DepositStatus;
import com.game.chess.Model.ManualDeposit;
import com.game.chess.Model.User;
import com.game.chess.Repository.ManualDepositRepository;
import com.game.chess.Repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class ManualDepositService {

    private final ManualDepositRepository depositRepository;
    private final SecureUploadService uploadService;
    private final UserRepository userRepository;
    private final LinksVerificationService linksVerificationService;
    private final WalletService walletService;

    @Value("${deposits.cbe.recipient-name:Biruk Lemma}")
    private String cbeRecipientName;

    @Value("${deposits.cbe.account-last4:5981}")
    private String cbeAccountLast4;

    @Value("${deposits.telebirr.recipient-name:Biruk Lemma}")
    private String telebirrRecipientName;

    @Value("${deposits.telebirr.account-last4:2446}")
    private String telebirrAccountLast4;

    // Safety switch: false means verification testing without wallet credit.
    @Value("${deposits.auto-settle:false}")
    private boolean autoSettle;

    @Transactional
    public ManualDeposit submitDeposit(
            Long userId,
            BigDecimal amount,
            MultipartFile file) {

        if (amount == null
                || amount.signum() <= 0
                || amount.scale() > 2) {

            throw new IllegalArgumentException(
                    "Deposit amount must be positive with at most 2 decimal places"
            );
        }

        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException(
                    "Please upload a receipt image."
            );
        }

        // Save receipt securely.
        String storedFilename = uploadService.saveReceipt(file);

        // Get user.
        User user = userRepository.getReferenceById(userId);

        // Create deposit.
        ManualDeposit deposit = new ManualDeposit();

        deposit.setUser(user);
        deposit.setAmount(amount);
        deposit.setBankReference("MANUAL-" + UUID.randomUUID());
        deposit.setReceiptFile(storedFilename);
        deposit.setStatus(DepositStatus.PENDING_ADMIN_REVIEW);
        deposit.setVerificationStatus("NOT_CHECKED");
        deposit.setVerificationMessage("Receipt submitted.");

        deposit = depositRepository.save(deposit);

        // Verify receipt through Links.et or development mock.
        try {

            Map<String, Object> result =
                    linksVerificationService.verifyImage(file.getBytes());

            processVerification(deposit, result);

        } catch (IOException | RuntimeException e) {

            log.warn(
                    "Receipt verification unavailable for deposit {}: {}",
                    deposit.getId(),
                    e.getMessage()
            );

            deposit.setVerificationStatus("REVIEW_REQUIRED");

            deposit.setVerificationMessage(
                    "Automatic verification unavailable. Administrator review required."
            );
        }

        return depositRepository.save(deposit);
    }

    private void processVerification(
            ManualDeposit deposit,
            Map<String, Object> result) {

        if (!Boolean.TRUE.equals(result.get("bankVerified"))) {

            requireReview(
                    deposit,
                    "The bank transaction could not be independently verified."
            );

            return;
        }

        String provider = stringValue(result.get("provider"));

        if (!provider.equals("CBE")
                && !provider.equals("TELEBIRR")) {

            requireReview(
                    deposit,
                    "Only CBE and Telebirr receipts are supported."
            );

            return;
        }

        Map<String, Object> receipt =
                asMap(result.get("receipt"));

        String expectedName;
        String expectedAccount;

        if (provider.equals("CBE")) {

            expectedName = cbeRecipientName;
            expectedAccount = cbeAccountLast4;

        } else {

            expectedName = telebirrRecipientName;
            expectedAccount = telebirrAccountLast4;
        }

        String recipientName;

        String recipientAccount;

        String reference;

        BigDecimal verifiedAmount;

        String currency;

        String transactionStatus;

        if (provider.equals("TELEBIRR")) {

            recipientName =
                    stringValue(receipt.get("creditedPartyName"));

            recipientAccount =
                    stringValue(receipt.get("creditedPartyAccountNo"));

            reference = firstNonBlank(
                    receipt.get("receiptNo"),
                    receipt.get("reference")
            );

            verifiedAmount =
                    parseAmount(receipt.get("settledAmount"));

            currency = stringValue(receipt.get("currency"));

            if (currency.isBlank()
                    && stringValue(receipt.get("settledAmount"))
                    .toLowerCase(Locale.ROOT).contains("birr")) {

                currency = "ETB";
            }

            transactionStatus =
                    stringValue(receipt.get("transactionStatus"));

        } else {

            recipientName =
                    stringValue(receipt.get("receiverName"));

            recipientAccount =
                    stringValue(receipt.get("receiverAccount"));

            reference = firstNonBlank(
                    receipt.get("reference"),
                    receipt.get("transactionReference")
            );

            verifiedAmount = firstValidAmount(
                    receipt.get("creditAmount"),
                    receipt.get("transferredAmount")
            );

            currency = stringValue(receipt.get("currency"));

            transactionStatus = firstNonBlank(
                    receipt.get("upstreamStatus"),
                    receipt.get("transactionStatus"),
                    receipt.get("status")
            );
        }

        // Validate recipient name.
        if (!matchesName(recipientName, expectedName)) {

            requireReview(
                    deposit,
                    "Receiving account name does not match."
            );

            return;
        }

        // Validate recipient account suffix.
        if (!matchesLastFour(recipientAccount, expectedAccount)) {

            requireReview(
                    deposit,
                    "Receiving account number does not match."
            );

            return;
        }

        // Validate amount.
        if (verifiedAmount == null
                || verifiedAmount.compareTo(deposit.getAmount()) != 0) {

            requireReview(
                    deposit,
                    "Verified payment amount does not match."
            );

            return;
        }

        // Validate currency.
        if (!currency.equalsIgnoreCase("ETB")) {

            requireReview(
                    deposit,
                    "Payment currency is not confirmed as ETB."
            );

            return;
        }

        // Validate bank transaction status.
        if (!isSuccessfulStatus(transactionStatus)) {

            requireReview(
                    deposit,
                    "Bank transaction is not completed."
            );

            return;
        }

        // Validate external transaction reference.
        if (reference.isBlank()) {

            requireReview(
                    deposit,
                    "Bank transaction reference is missing."
            );

            return;
        }

        // Check whether another deposit already used this reference.
        if (depositRepository
                .existsByPaymentProviderAndExternalReference(
                        provider,
                        reference
                )) {

            requireReview(
                    deposit,
                    "This bank transaction reference has already been submitted."
            );

            return;
        }

        // Save verification information.
        deposit.setPaymentProvider(provider);
        deposit.setExternalReference(reference);
        deposit.setVerificationStatus("VERIFIED");
        deposit.setVerificationMessage(
                "Bank verification and receiving-account checks passed."
        );
        deposit.setVerifiedAt(LocalDateTime.now());

        // Testing mode: never credit the wallet.
        if (!autoSettle) {

            deposit.setVerificationMessage(
                    "Links.et verified the receipt. Automatic settlement is disabled for testing."
            );

            log.info(
                    "Deposit {} verified by Links.et. Wallet credit skipped because testing mode is active.",
                    deposit.getId()
            );

            return;
        }

        // Automatic wallet credit.
        walletService.credit(
                deposit.getUser().getId(),
                deposit.getAmount(),
                "DEPOSIT:" + deposit.getId()
        );

        // Approve only after wallet credit succeeds.
        deposit.setStatus(DepositStatus.APPROVED);
        deposit.setAdminNote(
                "Automatically approved after bank verification."
        );
        deposit.setReviewedAt(LocalDateTime.now());

        log.info(
                "Deposit {} automatically approved for user {} through {}",
                deposit.getId(),
                deposit.getUser().getId(),
                provider
        );
    }

    private void requireReview(
            ManualDeposit deposit,
            String message) {

        deposit.setVerificationStatus("REVIEW_REQUIRED");
        deposit.setVerificationMessage(message);

        log.info(
                "Deposit {} requires review: {}",
                deposit.getId(),
                message
        );
    }

    private boolean matchesName(
            String actual,
            String expected) {

        return actual != null
                && !actual.isBlank()
                && actual.trim().equalsIgnoreCase(expected.trim());
    }

    private boolean matchesLastFour(
            String account,
            String expectedLastFour) {

        if (account == null
                || account.isBlank()
                || expectedLastFour == null
                || expectedLastFour.length() != 4) {

            return false;
        }

        String digits = account.replaceAll("\\D", "");

        return digits.length() >= 4
                && digits.endsWith(expectedLastFour);
    }

    private boolean isSuccessfulStatus(String status) {

        if (status == null) {
            return false;
        }

        String normalized = status.trim()
                .toLowerCase(Locale.ROOT);

        return normalized.equals("completed")
                || normalized.equals("success")
                || normalized.equals("successful")
                || normalized.equals("settled");
    }

    private BigDecimal firstValidAmount(
            Object first,
            Object second) {

        BigDecimal amount = parseAmount(first);

        return amount != null
                ? amount
                : parseAmount(second);
    }

    private BigDecimal parseAmount(Object value) {

        if (value == null) {
            return null;
        }

        String raw = value.toString()
                .replace(",", "")
                .replaceAll("(?i)birr|etb", "")
                .trim();

        try {

            return new BigDecimal(raw);

        } catch (NumberFormatException e) {

            return null;
        }
    }

    private String firstNonBlank(Object... values) {

        for (Object value : values) {

            String result = stringValue(value);

            if (!result.isBlank()) {
                return result;
            }
        }

        return "";
    }

    private String stringValue(Object value) {

        return value == null
                ? ""
                : value.toString().trim();
    }

    private Map<String, Object> asMap(Object value) {

        if (value instanceof Map<?, ?> map) {

            @SuppressWarnings("unchecked")
            Map<String, Object> result =
                    (Map<String, Object>) map;

            return result;
        }

        return Map.of();
    }

    public ManualDeposit getOrThrow(Long id) {

        return depositRepository.findById(id)
                .orElseThrow(() ->
                        new DepositNotFoundException(
                                "Deposit " + id + " not found"
                        )
                );
    }
}