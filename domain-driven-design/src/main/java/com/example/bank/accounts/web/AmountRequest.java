package com.example.bank.accounts.web;

import com.example.bank.shared.web.TextOnlyDeserializer;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import tools.jackson.databind.annotation.JsonDeserialize;

record AmountRequest(
        @NotNull(message = "Es obligatorio")
        @ValidAmount
        @JsonDeserialize(using = TextOnlyDeserializer.class)
        @Schema(example = "150.00")
        String amount) {

    BigDecimal toAmount() {
        return new BigDecimal(amount);
    }
}
