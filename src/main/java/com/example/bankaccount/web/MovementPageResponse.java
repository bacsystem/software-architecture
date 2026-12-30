package com.example.bankaccount.web;

import com.example.bankaccount.domain.Movement;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import org.springframework.data.domain.Page;

record MovementPageResponse(
        List<MovementResponse> items,
        @Schema(example = "0") int page,
        @Schema(example = "20") int size,
        @Schema(example = "1") long totalItems,
        @Schema(example = "1") int totalPages) {

    static MovementPageResponse from(Page<Movement> page) {
        return new MovementPageResponse(page.map(MovementResponse::from).getContent(),
                page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }
}
