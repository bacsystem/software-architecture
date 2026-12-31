package com.example.bank.accounts.web;

import com.example.bank.accounts.domain.MovementRepository;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

record MovementPageResponse(
        List<MovementResponse> items,
        @Schema(example = "0") int page,
        @Schema(example = "20") int size,
        @Schema(example = "1") long totalItems,
        @Schema(example = "1") long totalPages) {

    static MovementPageResponse from(MovementRepository.Page page) {
        return new MovementPageResponse(page.items().stream().map(MovementResponse::from).toList(),
                page.page(), page.size(), page.totalItems(), Math.ceilDiv(page.totalItems(), page.size()));
    }
}
