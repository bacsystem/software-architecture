package com.example.bank.cards.domain;

import com.example.bank.shared.AggregateRoot;
import com.example.bank.shared.BusinessRuleException;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/** Tarjeta de una cuenta. Del número solo conserva los 4 últimos dígitos y la huella. */
public final class Card extends AggregateRoot {

    private final CardId id;
    private final UUID accountId;
    private final CardholderName holderName;
    private final String lastFour;
    private final CardFingerprint fingerprint;
    private final ExpirationDate expiresOn;
    private final Instant createdAt;
    private final Set<BlockReason> blockReasons = EnumSet.noneOf(BlockReason.class);
    private Instant cancelledAt;

    private Card(CardId id, UUID accountId, CardholderName holderName, String lastFour, CardFingerprint fingerprint,
            ExpirationDate expiresOn, Set<BlockReason> blockReasons, Instant cancelledAt, Instant createdAt) {
        this.id = id;
        this.accountId = accountId;
        this.holderName = holderName;
        this.lastFour = lastFour;
        this.fingerprint = fingerprint;
        this.expiresOn = expiresOn;
        this.blockReasons.addAll(blockReasons);
        this.cancelledAt = cancelledAt;
        this.createdAt = createdAt;
    }

    public static Card issue(LinkedAccount account, CardNumber number, CardFingerprint fingerprint, Instant at) {
        account.requireActive();
        return new Card(CardId.random(), account.id(), account.holderName(), number.lastFour(), fingerprint,
                ExpirationDate.forCardIssuedAt(at), Set.of(), null, at);
    }

    /** Reconstruye una tarjeta guardada. */
    public static Card restore(CardId id, UUID accountId, CardholderName holderName, String lastFour,
            CardFingerprint fingerprint, ExpirationDate expiresOn, Set<BlockReason> blockReasons,
            Instant cancelledAt, Instant createdAt) {
        return new Card(id, accountId, holderName, lastFour, fingerprint, expiresOn, blockReasons, cancelledAt,
                createdAt);
    }

    public void block(BlockReason reason) {
        requireOpen();
        blockReasons.add(reason);
    }

    public void unblock(BlockReason reason) {
        requireOpen();
        blockReasons.remove(reason);
    }

    public void cancel(Instant at) {
        if (isOpen()) {
            cancelledAt = at;
            blockReasons.clear();
        }
    }

    private void requireOpen() {
        if (!isOpen()) {
            throw new BusinessRuleException(CardRule.CARD_CANCELLED);
        }
    }

    /** Vigente: no cancelada, aunque esté bloqueada. */
    public boolean isOpen() {
        return cancelledAt == null;
    }

    /** Se deduce de los datos: no puede haber una tarjeta activa con motivos de bloqueo. */
    public CardStatus status() {
        if (!isOpen()) {
            return CardStatus.CANCELLED;
        }
        return blockReasons.isEmpty() ? CardStatus.ACTIVE : CardStatus.BLOCKED;
    }

    public CardId id() {
        return id;
    }

    public UUID accountId() {
        return accountId;
    }

    public CardholderName holderName() {
        return holderName;
    }

    public String lastFour() {
        return lastFour;
    }

    public CardFingerprint fingerprint() {
        return fingerprint;
    }

    public ExpirationDate expiresOn() {
        return expiresOn;
    }

    public Set<BlockReason> blockReasons() {
        return Set.copyOf(blockReasons);
    }

    /** Nulo mientras la tarjeta esté vigente. */
    public Instant cancelledAt() {
        return cancelledAt;
    }

    public Instant createdAt() {
        return createdAt;
    }

    /** Sin el titular, para que no llegue al log. */
    @Override
    public String toString() {
        return "Card[id=" + id.value() + ", status=" + status() + "]";
    }
}
