package com.example.bank.cards.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.example.bank.cards.domain.CardFingerprint;
import com.example.bank.cards.domain.CardNumber;
import com.example.bank.cards.domain.CardRepository;
import com.example.bank.cards.domain.CardholderName;
import com.example.bank.shared.spring.SystemTime;
import java.time.Clock;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class CardServiceTest {

    @Test
    void generatesAnotherNumberWhenTheFingerprintAlreadyExists() {
        UUID accountId = UUID.randomUUID();
        CardAccounts accounts = mock();
        CardRepository cards = mock();
        Fingerprinter fingerprinter = mock();
        given(accounts.requireAbleToHaveCards(accountId)).willReturn(new CardholderName("Ana Pérez"));
        given(fingerprinter.of(any()))
                .willReturn(new CardFingerprint("repeated"), new CardFingerprint("new"));
        given(cards.add(any())).willReturn(false, true);

        IssuedCard issued = new CardService(accounts, cards, fingerprinter, new SystemTime(Clock.systemUTC()))
                .issue(accountId);

        ArgumentCaptor<CardNumber> candidates = ArgumentCaptor.captor();
        verify(fingerprinter, times(2)).of(candidates.capture());
        assertThat(candidates.getAllValues()).doesNotHaveDuplicates().last().isEqualTo(issued.number());
        assertThat(issued.card().fingerprint().value()).isEqualTo("new");
        assertThat(issued.card().lastFour()).isEqualTo(issued.number().lastFour());
    }
}
