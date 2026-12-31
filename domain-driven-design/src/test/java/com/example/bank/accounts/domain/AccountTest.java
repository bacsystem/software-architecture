package com.example.bank.accounts.domain;

import static com.example.bank.accounts.domain.AccountFixtures.ANA;
import static com.example.bank.accounts.domain.AccountFixtures.LIMITS;
import static com.example.bank.accounts.domain.AccountFixtures.NOON;
import static com.example.bank.accounts.domain.AccountFixtures.assertRule;
import static com.example.bank.accounts.domain.AccountFixtures.empty;
import static com.example.bank.accounts.domain.AccountFixtures.funded;
import static com.example.bank.accounts.domain.AccountFixtures.money;
import static com.example.bank.accounts.domain.AccountFixtures.pen;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AccountTest {

    @Test
    void opensActiveWithZeroBalance() {
        Account account = empty(Currency.PEN);

        assertThat(account.balance()).isEqualTo(pen("0.00"));
        assertThat(account.number().value()).isEqualTo("00000000000042");
        assertThat(account.holder()).isEqualTo(ANA);
        assertThat(account.status()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(account.pullEvents()).isEmpty();
    }

    @Test
    void aSuspendedApplicantCannotOpenAccounts() {
        assertRule(AccountRule.CUSTOMER_SUSPENDED,
                () -> Account.open(AccountNumber.of(42), new Applicant(ANA, true), Currency.PEN, NOON));
    }

    // Con ar-EG, String.format sin Locale produce dígitos arábigo-índicos.
    @Test
    void numbersTheAccountWithAsciiDigitsWhateverTheDefaultLocale() {
        Locale original = Locale.getDefault();
        Locale.setDefault(Locale.forLanguageTag("ar-EG"));
        try {
            assertThat(AccountNumber.of(42).value()).isEqualTo("00000000000042");
        } finally {
            Locale.setDefault(original);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "42", "000000000000420", "0000000000004A"})
    void rejectsInvalidNumbers(String number) {
        assertThatIllegalArgumentException().isThrownBy(() -> new AccountNumber(number));
    }

    @Test
    void everyOperationUpdatesTheBalanceAndReturnsItsMovement() {
        Account account = empty(Currency.PEN);
        UUID transferId = UUID.randomUUID();

        assertMovement(account, account.deposit(pen("100"), NOON), MovementType.DEPOSIT, "100.00", "100.00", null);
        assertMovement(account, account.withdraw(pen("30.5"), LIMITS, NOON),
                MovementType.WITHDRAWAL, "30.50", "69.50", null);
        assertMovement(account, account.transferOut(pen("9.50"), transferId, LIMITS, NOON),
                MovementType.TRANSFER_OUT, "9.50", "60.00", transferId);
        assertMovement(account, account.transferIn(pen("1.00"), transferId, NOON),
                MovementType.TRANSFER_IN, "1.00", "61.00", transferId);
        assertThat(account.balance()).isEqualTo(pen("61.00"));
    }

    @Test
    void allowsWithdrawingTheWholeBalance() {
        Account account = funded(Currency.PEN, "10.00");

        account.withdraw(pen("10.00"), LIMITS, NOON);

        assertThat(account.balance()).isEqualTo(pen("0.00"));
    }

    @Test
    void rejectsDebitsAboveTheBalanceWithoutChangingIt() {
        Account account = funded(Currency.PEN, "10.00");

        assertRule(AccountRule.INSUFFICIENT_FUNDS, () -> account.withdraw(pen("10.01"), LIMITS, NOON));
        assertRule(AccountRule.INSUFFICIENT_FUNDS,
                () -> account.transferOut(pen("10.01"), UUID.randomUUID(), LIMITS, NOON));
        assertThat(account.balance()).isEqualTo(pen("10.00"));
    }

    @Test
    void operatesOnlyInItsCurrency() {
        Account account = funded(Currency.PEN, "10.00");
        Money dollar = money("1.00", Currency.USD);

        assertRule(AccountRule.CURRENCY_MISMATCH, () -> account.deposit(dollar, NOON));
        assertRule(AccountRule.CURRENCY_MISMATCH, () -> account.withdraw(dollar, LIMITS, NOON));
        assertThat(account.balance()).isEqualTo(pen("10.00"));
    }

    @Test
    void rejectsOperationsWithoutMoney() {
        Account account = funded(Currency.PEN, "10.00");

        assertThatIllegalArgumentException().isThrownBy(() -> account.deposit(pen("0"), NOON));
        assertThatIllegalArgumentException().isThrownBy(() -> account.withdraw(pen("0"), LIMITS, NOON));
    }

    @Test
    void neverPrintsTheHolder() {
        assertThat(empty(Currency.PEN) + " " + ANA).doesNotContain("Pérez");
    }

    private static void assertMovement(Account account, Movement movement, MovementType type, String amount,
            String balanceAfter, UUID transferId) {
        assertThat(movement.accountId()).isEqualTo(account.id());
        assertThat(movement.type()).isEqualTo(type);
        assertThat(movement.amount()).isEqualTo(pen(amount));
        assertThat(movement.balanceAfter()).isEqualTo(pen(balanceAfter));
        assertThat(movement.transferId()).isEqualTo(transferId);
        assertThat(movement.createdAt()).isEqualTo(NOON);
    }
}
