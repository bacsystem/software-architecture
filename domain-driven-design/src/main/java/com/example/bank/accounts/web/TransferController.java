package com.example.bank.accounts.web;

import com.example.bank.accounts.application.AccountService;
import com.example.bank.accounts.application.MoneyService;
import com.example.bank.shared.web.ApiErrors;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/transfers")
class TransferController {

    private final MoneyService money;

    TransferController(MoneyService money) {
        this.money = money;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @ApiErrors(notFound = AccountService.ACCOUNT_NOT_FOUND,
            rules = {"SAME_ACCOUNT_TRANSFER", "ACCOUNT_CLOSED", "ACCOUNT_FROZEN", "CURRENCY_MISMATCH",
                    "INSUFFICIENT_FUNDS", "DAILY_LIMIT_EXCEEDED"}, locks = true)
    TransferResponse transfer(@Valid @RequestBody TransferRequest request) {
        return TransferResponse.from(money.transfer(request.sourceAccountId(), request.targetAccountId(),
                request.toAmount()));
    }
}
