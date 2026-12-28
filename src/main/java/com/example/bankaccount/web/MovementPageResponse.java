package com.example.bankaccount.web;

import com.example.bankaccount.domain.Movement;
import java.util.List;
import org.springframework.data.domain.Page;

record MovementPageResponse(List<MovementResponse> items, int page, int size, long totalItems, int totalPages) {

    static MovementPageResponse from(Page<Movement> page) {
        return new MovementPageResponse(page.map(MovementResponse::from).getContent(),
                page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }
}
