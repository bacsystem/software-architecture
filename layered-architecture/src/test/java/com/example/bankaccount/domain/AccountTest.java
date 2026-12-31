package com.example.bankaccount.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.example.bankaccount.domain.BusinessRuleException.Rule;
import com.example.bankaccount.support.TestCustomers;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AccountTest {

    private static final Instant NOW = Instant.parse("2026-12-27T15:04:05Z");

    private final Account account = new Account(42, TestCustomers.customer("Ana", "Pérez"), Currency.PEN, NOW);

    @Test
    void opensWithZeroBalanceAndPaddedNumber() {
        assertThat(account.getBalance()).isEqualTo("0.00");
        assertThat(account.getAccountNumber()).isEqualTo("00000000000042");
    }

    // Con ar-EG, String.format sin Locale produce dígitos arábigo-índicos.
    @Test
    void numbersTheAccountWithAsciiDigitsWhateverTheDefaultLocale() {
        Locale original = Locale.getDefault();
        Locale.setDefault(Locale.forLanguageTag("ar-EG"));
        try {
            assertThat(new Account(42, TestCustomers.customer("Ana", "Pérez"), Currency.PEN, NOW).getAccountNumber())
                    .isEqualTo("00000000000042");
        } finally {
            Locale.setDefault(original);
        }
    }

    @Test
    void everyOperationUpdatesTheBalanceAndReturnsItsMovement() {
        UUID transferId = UUID.randomUUID();

        assertMovement(account.deposit(new BigDecimal("100"), NOW),
                MovementType.DEPOSIT, "100.00", "100.00", null);
        assertMovement(account.withdraw(new BigDecimal("30.5"), NOW),
                MovementType.WITHDRAWAL, "30.50", "69.50", null);
        assertMovement(account.transferOut(new BigDecimal("9.50"), transferId, NOW),
                MovementType.TRANSFER_OUT, "9.50", "60.00", transferId);
        assertMovement(account.transferIn(new BigDecimal("1.00"), transferId, NOW),
                MovementType.TRANSFER_IN, "1.00", "61.00", transferId);
        assertThat(account.getBalance()).isEqualTo("61.00");
    }

    @Test
    void allowsWithdrawingTheWholeBalance() {
        account.deposit(new BigDecimal("10.00"), NOW);

        account.withdraw(new BigDecimal("10.00"), NOW);

        assertThat(account.getBalance()).isEqualTo("0.00");
    }

    @Test
    void rejectsDebitsAboveTheBalanceWithoutChangingIt() {
        account.deposit(new BigDecimal("10.00"), NOW);

        assertThatExceptionOfType(BusinessRuleException.class)
                .isThrownBy(() -> account.withdraw(new BigDecimal("10.01"), NOW))
                .satisfies(e -> assertThat(e.rule()).isEqualTo(Rule.INSUFFICIENT_FUNDS));
        assertThatExceptionOfType(BusinessRuleException.class)
                .isThrownBy(() -> account.transferOut(new BigDecimal("10.01"), UUID.randomUUID(), NOW));
        assertThat(account.getBalance()).isEqualTo("10.00");
    }

    @Test
    void rejectsInvalidAmounts() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> account.deposit(new BigDecimal("0.001"), NOW));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> account.withdraw(new BigDecimal("-1"), NOW));
    }

    private static void assertMovement(Movement movement, MovementType type, String amount,
            String balanceAfter, UUID transferId) {
        assertThat(movement.getType()).isEqualTo(type);
        assertThat(movement.getAmount()).isEqualTo(amount);
        assertThat(movement.getBalanceAfter()).isEqualTo(balanceAfter);
        assertThat(movement.getTransferId()).isEqualTo(transferId);
        assertThat(movement.getCreatedAt()).isEqualTo(NOW);
    }
}
