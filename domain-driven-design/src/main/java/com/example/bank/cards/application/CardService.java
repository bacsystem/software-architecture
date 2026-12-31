package com.example.bank.cards.application;

import com.example.bank.cards.domain.BlockReason;
import com.example.bank.cards.domain.Card;
import com.example.bank.cards.domain.CardId;
import com.example.bank.cards.domain.CardNumber;
import com.example.bank.cards.domain.CardRepository;
import com.example.bank.cards.domain.CardRule;
import com.example.bank.cards.domain.CardholderName;
import com.example.bank.shared.BusinessRuleException;
import com.example.bank.shared.NotFoundException;
import com.example.bank.shared.spring.SystemTime;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Casos de uso de las tarjetas, y su reacción a los cambios de la cuenta. */
@Service
public class CardService {

    public static final String CARD_NOT_FOUND = "CARD_NOT_FOUND";

    private final CardAccounts accounts;
    private final CardRepository cards;
    private final Fingerprinter fingerprinter;
    private final SystemTime time;
    private final SecureRandom random = new SecureRandom();

    CardService(CardAccounts accounts, CardRepository cards, Fingerprinter fingerprinter, SystemTime time) {
        this.accounts = accounts;
        this.cards = cards;
        this.fingerprinter = fingerprinter;
        this.time = time;
    }

    @Transactional
    public IssuedCard issue(UUID accountId) {
        CardholderName holderName = accounts.requireAbleToHaveCards(accountId);
        if (cards.hasOpenCard(accountId)) {
            throw new BusinessRuleException(CardRule.ACTIVE_CARD_EXISTS);
        }
        Instant now = time.now();
        CardNumber number;
        Card card;
        do {
            number = CardNumber.random(random);
            card = Card.issue(accountId, holderName, number, fingerprinter.of(number), now);
        } while (!cards.add(card));
        return new IssuedCard(card, number);
    }

    @Transactional(readOnly = true)
    public Card get(UUID cardId) {
        return cards.find(new CardId(cardId)).orElseThrow(() -> notFound(cardId));
    }

    @Transactional(readOnly = true)
    public List<Card> list(UUID accountId) {
        accounts.requireExisting(accountId);
        return cards.findByAccount(accountId);
    }

    /** Bloquea a petición del titular. */
    @Transactional
    public Card block(UUID cardId) {
        return change(cardId, card -> card.block(BlockReason.CARDHOLDER_REQUEST));
    }

    /** Retira la petición del titular. La tarjeta sigue bloqueada si su cuenta está congelada. */
    @Transactional
    public Card unblock(UUID cardId) {
        return change(cardId, card -> card.unblock(BlockReason.CARDHOLDER_REQUEST));
    }

    @Transactional
    public Card cancel(UUID cardId) {
        return change(cardId, card -> card.cancel(time.now()));
    }

    @Transactional
    public void accountFrozen(UUID accountId) {
        changeOpenCardOf(accountId, card -> card.block(BlockReason.ACCOUNT_FROZEN));
    }

    @Transactional
    public void accountUnfrozen(UUID accountId) {
        changeOpenCardOf(accountId, card -> card.unblock(BlockReason.ACCOUNT_FROZEN));
    }

    @Transactional
    public void accountClosed(UUID accountId) {
        changeOpenCardOf(accountId, card -> card.cancel(time.now()));
    }

    private Card change(UUID cardId, Consumer<Card> action) {
        Card card = cards.lock(new CardId(cardId)).orElseThrow(() -> notFound(cardId));
        action.accept(card);
        cards.save(card);
        return card;
    }

    private void changeOpenCardOf(UUID accountId, Consumer<Card> action) {
        cards.lockOpenOf(accountId).ifPresent(card -> {
            action.accept(card);
            cards.save(card);
        });
    }

    private static NotFoundException notFound(UUID cardId) {
        return new NotFoundException(CARD_NOT_FOUND, "No existe la tarjeta " + cardId);
    }
}
