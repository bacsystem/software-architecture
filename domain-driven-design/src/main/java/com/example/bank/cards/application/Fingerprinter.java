package com.example.bank.cards.application;

import com.example.bank.cards.domain.CardFingerprint;
import com.example.bank.cards.domain.CardNumber;

public interface Fingerprinter {

    CardFingerprint of(CardNumber number);
}
