package com.game.chess.Model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@Entity
@Table(name = "manual_deposits")
public class ManualDeposit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    // Internal deposit reference
    @Column(name = "bank_reference")
    private String bankReference;

    // Uploaded receipt filename
    @Column(name = "receipt_file", nullable = false)
    private String receiptFile;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private DepositStatus status = DepositStatus.PENDING;

    // CBE or TELEBIRR
    @Column(name = "payment_provider", length = 30)
    private String paymentProvider;

    // Actual reference returned by the bank
    @Column(name = "external_reference", length = 150)
    private String externalReference;

    // NOT_CHECKED, VERIFIED, FAILED, REVIEW_REQUIRED
    @Column(name = "verification_status",
            nullable = false,
            length = 30)
    private String verificationStatus = "NOT_CHECKED";

    @Column(name = "verification_message", length = 500)
    private String verificationMessage;

    @Column(name = "verified_at")
    private LocalDateTime verifiedAt;

    @Column(name = "admin_note")
    private String adminNote;

    @Column(name = "reviewed_by")
    private Long reviewedBy;

    @Version
    private Long version;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;
}