package com.example.bank.cards.infrastructure;

import com.example.bank.cards.application.Fingerprinter;
import com.example.bank.cards.domain.CardFingerprint;
import com.example.bank.cards.domain.CardNumber;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Identifica un número de tarjeta sin guardarlo. La clave impide deducirlo probando números. */
@Component
class HmacFingerprinter implements Fingerprinter {

    private static final Logger log = LoggerFactory.getLogger(HmacFingerprinter.class);
    private static final String ALGORITHM = "HmacSHA256";
    // Valor por defecto de application.yaml.
    private static final String DEMO_KEY = "demo-only-fingerprint-key";

    private final SecretKeySpec key;

    HmacFingerprinter(@Value("${cards.fingerprint-key}") String key) {
        if (key.isBlank()) {
            throw new IllegalArgumentException("CARD_FINGERPRINT_KEY no puede estar vacía");
        }
        if (key.equals(DEMO_KEY)) {
            log.warn("Se usa la clave pública de la demo: define CARD_FINGERPRINT_KEY con un valor secreto");
        }
        this.key = new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), ALGORITHM);
    }

    @Override
    public CardFingerprint of(CardNumber number) {
        byte[] hash = newMac().doFinal(number.value().getBytes(StandardCharsets.UTF_8));
        return new CardFingerprint(HexFormat.of().formatHex(hash));
    }

    // Mac no admite uso concurrente: cada llamada necesita su propia instancia.
    private Mac newMac() {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            return mac;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se puede calcular " + ALGORITHM, e);
        }
    }
}
