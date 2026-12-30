package com.example.bankaccount.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.example.bankaccount.domain.Account;
import com.example.bankaccount.domain.AccountRepository;
import com.example.bankaccount.domain.Card;
import com.example.bankaccount.domain.CardNumber;
import com.example.bankaccount.domain.CardRepository;
import com.example.bankaccount.domain.Currency;
import com.example.bankaccount.support.TestCustomers;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class CardServiceTest {

    @Test
    void generatesAnotherNumberWhenTheFingerprintAlreadyExists() {
        UUID accountId = UUID.randomUUID();
        AccountRepository accounts = mock();
        CardRepository cards = mock();
        CardFingerprint fingerprint = mock();
        given(accounts.findByIdForUpdate(accountId))
                .willReturn(Optional.of(
                        new Account(1, TestCustomers.customer("Ana", "Pérez"), Currency.PEN, Instant.now())));
        given(fingerprint.of(any())).willReturn("repeated", "new");
        given(cards.existsByNumberFingerprint("repeated")).willReturn(true);
        given(cards.save(any(Card.class))).will(returnsFirstArg());

        IssuedCard issued = new CardService(accounts, cards, fingerprint).issue(accountId);

        ArgumentCaptor<CardNumber> candidates = ArgumentCaptor.captor();
        verify(fingerprint, times(2)).of(candidates.capture());
        assertThat(candidates.getAllValues()).doesNotHaveDuplicates().last().isEqualTo(issued.number());
        assertThat(issued.card().getNumberFingerprint()).isEqualTo("new");
        assertThat(issued.card().getLastFour()).isEqualTo(issued.number().lastFour());
    }
}
