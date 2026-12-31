package com.example.bankaccount.domain;

import com.example.bankaccount.domain.BusinessRuleException.Rule;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.UUID;

/** Tarjeta de una cuenta. Del número solo conserva los 4 últimos dígitos y la huella. */
@Entity
@Table(name = "card")
public class Card {

    private static final int VALIDITY_YEARS = 5;

    // Sin @GeneratedValue: la emisión usa INSERT ... ON CONFLICT y necesita el id antes de guardar.
    @Id
    private UUID id;

    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    @Column(name = "holder_name", nullable = false, updatable = false, length = 120)
    private String holderName;

    @Column(name = "last_four", nullable = false, updatable = false, length = 4)
    private String lastFour;

    @Column(name = "number_fingerprint", nullable = false, updatable = false, length = 64)
    private String numberFingerprint;

    @Column(name = "expires_on", nullable = false, updatable = false)
    private LocalDate expiresOn;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private CardStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Card() {
    }

    public Card(Account account, CardNumber number, String numberFingerprint, Instant createdAt) {
        this.id = UUID.randomUUID();
        this.accountId = account.getId();
        this.holderName = account.getHolderName();
        this.lastFour = number.lastFour();
        this.numberFingerprint = numberFingerprint;
        this.expiresOn = expiryFor(createdAt);
        this.status = CardStatus.ACTIVE;
        this.createdAt = createdAt;
    }

    public void block() {
        requireNotCancelled();
        status = CardStatus.BLOCKED;
    }

    public void unblock() {
        requireNotCancelled();
        status = CardStatus.ACTIVE;
    }

    public void cancel() {
        status = CardStatus.CANCELLED;
    }

    private void requireNotCancelled() {
        if (status == CardStatus.CANCELLED) {
            throw new BusinessRuleException(Rule.CARD_CANCELLED);
        }
    }

    private static LocalDate expiryFor(Instant createdAt) {
        return YearMonth.from(createdAt.atOffset(ZoneOffset.UTC)).plusYears(VALIDITY_YEARS).atEndOfMonth();
    }

    public UUID getId() {
        return id;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public String getHolderName() {
        return holderName;
    }

    public String getLastFour() {
        return lastFour;
    }

    public String getNumberFingerprint() {
        return numberFingerprint;
    }

    public LocalDate getExpiresOn() {
        return expiresOn;
    }

    public CardStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
