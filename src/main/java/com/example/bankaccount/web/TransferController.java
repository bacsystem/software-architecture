package com.example.bankaccount.web;

import com.example.bankaccount.application.MoneyService;
import com.example.bankaccount.domain.Money;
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
    @ApiErrors({ErrorCode.VALIDATION_ERROR, ErrorCode.ACCOUNT_NOT_FOUND, ErrorCode.SAME_ACCOUNT_TRANSFER,
            ErrorCode.CURRENCY_MISMATCH, ErrorCode.INSUFFICIENT_FUNDS})
    TransferResponse transfer(@Valid @RequestBody TransferRequest request) {
        return TransferResponse.from(money.transfer(request.sourceAccountId(), request.targetAccountId(),
                Money.parse(request.amount())));
    }
}
