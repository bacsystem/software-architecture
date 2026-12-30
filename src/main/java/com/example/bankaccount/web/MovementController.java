package com.example.bankaccount.web;

import com.example.bankaccount.application.AccountService;
import com.example.bankaccount.application.MoneyService;
import com.example.bankaccount.domain.Money;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/accounts/{id}")
class MovementController {

    private final MoneyService money;
    private final AccountService accounts;

    MovementController(MoneyService money, AccountService accounts) {
        this.money = money;
        this.accounts = accounts;
    }

    @PostMapping("/deposits")
    @ResponseStatus(HttpStatus.CREATED)
    @ApiErrors({ErrorCode.VALIDATION_ERROR, ErrorCode.ACCOUNT_NOT_FOUND})
    MovementResponse deposit(@PathVariable UUID id, @Valid @RequestBody AmountRequest request) {
        return MovementResponse.from(money.deposit(id, Money.parse(request.amount())));
    }

    @PostMapping("/withdrawals")
    @ResponseStatus(HttpStatus.CREATED)
    @ApiErrors({ErrorCode.VALIDATION_ERROR, ErrorCode.ACCOUNT_NOT_FOUND, ErrorCode.INSUFFICIENT_FUNDS})
    MovementResponse withdraw(@PathVariable UUID id, @Valid @RequestBody AmountRequest request) {
        return MovementResponse.from(money.withdraw(id, Money.parse(request.amount())));
    }

    // El tope de page evita que el desplazamiento (page * size) desborde un int.
    @GetMapping("/movements")
    @ApiErrors({ErrorCode.VALIDATION_ERROR, ErrorCode.ACCOUNT_NOT_FOUND})
    MovementPageResponse movements(@PathVariable UUID id,
            @RequestParam(defaultValue = "0")
            @Min(value = 0, message = "Debe ser 0 o más")
            @Max(value = 1_000_000, message = "Debe ser 1000000 o menos") int page,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "Debe estar entre 1 y 100")
            @Max(value = 100, message = "Debe estar entre 1 y 100") int size) {
        return MovementPageResponse.from(accounts.movements(id, page, size));
    }
}
