package com.example.bank.accounts.web;

import com.example.bank.accounts.domain.FundsTransfer;
import com.example.bank.accounts.domain.Movement;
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

    static TransferResponse from(FundsTransfer.Result transfer) {
        Movement out = transfer.out();
        return new TransferResponse(transfer.transferId(), out.accountId().value(),
                transfer.in().accountId().value(), out.amount().format(), out.amount().currency().name(),
                out.createdAt());
    }
}
