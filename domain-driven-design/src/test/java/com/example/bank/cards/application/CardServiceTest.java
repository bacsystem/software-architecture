package com.example.bank.cards.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.example.bank.cards.domain.CardFingerprint;
import com.example.bank.cards.domain.CardNumber;
import com.example.bank.cards.domain.CardRepository;
import com.example.bank.cards.domain.CardRule;
import com.example.bank.cards.domain.CardholderName;
import com.example.bank.cards.domain.LinkedAccount;
import com.example.bank.shared.BusinessRuleException;
import com.example.bank.shared.spring.SystemTime;
import java.time.Clock;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;

class CardServiceTest {

    private final UUID accountId = UUID.randomUUID();
    private final CardAccounts accounts = mock();
    private final CardRepository cards = mock();
    private final Fingerprinter fingerprinter = mock();
    private final CardService service =
            new CardService(accounts, cards, fingerprinter, new SystemTime(Clock.systemUTC()));

    @Test
    void generatesAnotherNumberWhenTheFingerprintAlreadyExists() {
        givenAccount(LinkedAccount.Status.ACTIVE);
        given(fingerprinter.of(any()))
                .willReturn(new CardFingerprint("repeated"), new CardFingerprint("new"));
        given(cards.add(any())).willReturn(false, true);

        IssuedCard issued = service.issue(accountId);

        ArgumentCaptor<CardNumber> candidates = ArgumentCaptor.captor();
        verify(fingerprinter, times(2)).of(candidates.capture());
        assertThat(candidates.getAllValues()).doesNotHaveDuplicates().last().isEqualTo(issued.number());
        assertThat(issued.card().fingerprint().value()).isEqualTo("new");
        assertThat(issued.card().lastFour()).isEqualTo(issued.number().lastFour());
    }

    /** El estado de la cuenta se comprueba antes que la tarjeta vigente. */
    @ParameterizedTest
    @CsvSource({"ACTIVE, ACTIVE_CARD_EXISTS", "FROZEN, ACCOUNT_FROZEN", "CLOSED, ACCOUNT_CLOSED"})
    void doesNotIssueASecondCard(LinkedAccount.Status status, CardRule rule) {
        givenAccount(status);
        given(cards.hasOpenCard(accountId)).willReturn(true);

        assertThatExceptionOfType(BusinessRuleException.class).isThrownBy(() -> service.issue(accountId))
                .satisfies(e -> assertThat(e.rule()).isEqualTo(rule));

        verify(cards, never()).add(any());
    }

    private void givenAccount(LinkedAccount.Status status) {
        given(accounts.lock(accountId))
                .willReturn(new LinkedAccount(accountId, new CardholderName("Ana Pérez"), status));
    }
}
