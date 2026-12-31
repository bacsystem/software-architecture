package com.example.bank.cards.infrastructure;

import com.example.bank.cards.domain.BlockReason;
import com.example.bank.cards.domain.Card;
import com.example.bank.cards.domain.CardFingerprint;
import com.example.bank.cards.domain.CardId;
import com.example.bank.cards.domain.CardholderName;
import com.example.bank.cards.domain.ExpirationDate;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

/** Fila de una tarjeta. Las reglas están en {@link Card}; esta clase solo traduce a columnas. */
@Entity
@Table(schema = "cards", name = "card")
class CardEntity {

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
    @Column(name = "block_reasons", nullable = false, length = 20)
    private Set<BlockReason> blockReasons;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected CardEntity() {
    }

    static CardEntity from(Card card) {
        CardEntity entity = new CardEntity();
        entity.id = card.id().value();
        entity.accountId = card.accountId();
        entity.holderName = card.holderName().value();
        entity.lastFour = card.lastFour();
        entity.numberFingerprint = card.fingerprint().value();
        entity.expiresOn = card.expiresOn().value();
        entity.blockReasons = card.blockReasons();
        entity.cancelledAt = card.cancelledAt();
        entity.createdAt = card.createdAt();
        return entity;
    }

    Card toDomain() {
        return Card.restore(new CardId(id), accountId, new CardholderName(holderName), lastFour,
                new CardFingerprint(numberFingerprint), new ExpirationDate(expiresOn), blockReasons, cancelledAt,
                createdAt);
    }
}
