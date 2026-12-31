package com.example.bank.accounts.domain;

import com.example.bank.shared.BusinessRuleException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Mueve dinero entre dos cuentas. Es un servicio de dominio: la regla no pertenece a ninguna de las dos. */
public final class FundsTransfer {

    public record Result(UUID transferId, Movement out, Movement in) {
    }

    public static void requireDifferentAccounts(AccountId source, AccountId target) {
        if (source.equals(target)) {
            throw new BusinessRuleException(AccountRule.SAME_ACCOUNT_TRANSFER);
        }
    }

    /** Comprueba las dos cuentas antes de cargar la primera: si se rechaza, ninguna cambia. */
    public Result transfer(Account source, Account target, BigDecimal amount, DailyLimitPolicy limits, Instant at) {
        requireDifferentAccounts(source.id(), target.id());
        source.requireActive();
        target.requireOpen();
        source.balance().requireSameCurrency(target.balance());

        Money money = Money.forOperation(amount, source.currency());
        UUID transferId = UUID.randomUUID();
        Movement out = source.transferOut(money, transferId, limits, at);
        Movement in = target.transferIn(money, transferId, at);
        return new Result(transferId, out, in);
    }
}
