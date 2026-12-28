package com.example.bankaccount.application;

import com.example.bankaccount.domain.Account;
import com.example.bankaccount.domain.AccountNotFoundException;
import com.example.bankaccount.domain.AccountRepository;
import com.example.bankaccount.domain.BusinessRuleException;
import com.example.bankaccount.domain.BusinessRuleException.Rule;
import com.example.bankaccount.domain.Card;
import com.example.bankaccount.domain.CardNotFoundException;
import com.example.bankaccount.domain.CardNumber;
import com.example.bankaccount.domain.CardRepository;
import com.example.bankaccount.domain.CardStatus;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Emisión y estado de las tarjetas. Los cambios bloquean la fila antes de comprobar las reglas. */
@Service
public class CardService {

    private final AccountRepository accounts;
    private final CardRepository cards;
    private final CardFingerprint fingerprint;
    private final SecureRandom random = new SecureRandom();

    CardService(AccountRepository accounts, CardRepository cards, CardFingerprint fingerprint) {
        this.accounts = accounts;
        this.cards = cards;
        this.fingerprint = fingerprint;
    }

    @Transactional
    public IssuedCard issue(UUID accountId) {
        // El bloqueo de la cuenta evita que dos emisiones simultáneas pasen la comprobación.
        Account account = accounts.findByIdForUpdate(accountId)
                .orElseThrow(() -> new AccountNotFoundException(accountId));
        if (cards.existsByAccountIdAndStatusNot(accountId, CardStatus.CANCELLED)) {
            throw new BusinessRuleException(Rule.ACTIVE_CARD_EXISTS);
        }

        CardNumber number;
        String numberFingerprint;
        do {
            number = CardNumber.random(random);
            numberFingerprint = fingerprint.of(number);
        } while (cards.existsByNumberFingerprint(numberFingerprint));

        // PostgreSQL guarda microsegundos: sin truncar, la respuesta no coincidiría con lo guardado.
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        return new IssuedCard(cards.save(new Card(account, number, numberFingerprint, now)), number);
    }

    @Transactional(readOnly = true)
    public Card get(UUID cardId) {
        return cards.findById(cardId).orElseThrow(() -> new CardNotFoundException(cardId));
    }

    @Transactional(readOnly = true)
    public List<Card> list(UUID accountId) {
        if (!accounts.existsById(accountId)) {
            throw new AccountNotFoundException(accountId);
        }
        return cards.findByAccountIdOrderByCreatedAtDesc(accountId);
    }

    @Transactional
    public Card block(UUID cardId) {
        Card card = lock(cardId);
        card.block();
        return card;
    }

    @Transactional
    public Card unblock(UUID cardId) {
        Card card = lock(cardId);
        card.unblock();
        return card;
    }

    @Transactional
    public Card cancel(UUID cardId) {
        Card card = lock(cardId);
        card.cancel();
        return card;
    }

    private Card lock(UUID cardId) {
        return cards.findByIdForUpdate(cardId).orElseThrow(() -> new CardNotFoundException(cardId));
    }
}
