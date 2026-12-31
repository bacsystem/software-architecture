package com.example.bank.cards.infrastructure;

import com.example.bank.cards.domain.Card;
import com.example.bank.cards.domain.CardId;
import com.example.bank.cards.domain.CardRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
class JpaCardRepository implements CardRepository {

    private final CardJpa jpa;

    JpaCardRepository(CardJpa jpa) {
        this.jpa = jpa;
    }

    @Override
    public boolean add(Card card) {
        return jpa.insertIfAbsent(card.id().value(), card.accountId(), card.holderName().value(), card.lastFour(),
                card.fingerprint().value(), card.expiresOn().value(), card.createdAt()) == 1;
    }

    @Override
    public void save(Card card) {
        jpa.save(CardEntity.from(card));
    }

    @Override
    public Optional<Card> find(CardId id) {
        return jpa.findById(id.value()).map(CardEntity::toDomain);
    }

    @Override
    public Optional<Card> lock(CardId id) {
        return jpa.findForUpdate(id.value()).map(CardEntity::toDomain);
    }

    @Override
    public Optional<Card> lockOpenOf(UUID accountId) {
        return jpa.findOpenForUpdate(accountId).map(CardEntity::toDomain);
    }

    @Override
    public boolean hasOpenCard(UUID accountId) {
        return jpa.existsByAccountIdAndCancelledAtIsNull(accountId);
    }

    @Override
    public List<Card> findByAccount(UUID accountId) {
        return jpa.findByAccountIdOrderByCreatedAtDescIdDesc(accountId).stream().map(CardEntity::toDomain).toList();
    }
}
