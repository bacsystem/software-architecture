package com.example.bankaccount.web;

import com.example.bankaccount.application.Transfer;
import com.example.bankaccount.domain.Money;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

record TransferResponse(
        UUID transferId,
        UUID sourceAccountId,
        UUID targetAccountId,
        @Schema(example = "50.00") String amount,
        @Schema(example = "PEN") String currency,
        Instant createdAt) {

    static TransferResponse from(Transfer transfer) {
        return new TransferResponse(transfer.transferId(), transfer.sourceAccountId(), transfer.targetAccountId(),
                Money.format(transfer.amount()), transfer.currency().name(), transfer.createdAt());
    }
}
