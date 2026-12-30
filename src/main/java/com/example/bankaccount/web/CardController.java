package com.example.bankaccount.web;

import com.example.bankaccount.application.CardService;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class CardController {

    private final CardService service;

    CardController(CardService service) {
        this.service = service;
    }

    // no-store: la respuesta lleva el número completo y ninguna caché debe conservarlo.
    // springdoc no deduce el 201 de ResponseEntity.created; lo toma de @ResponseStatus.
    @PostMapping("/accounts/{id}/cards")
    @ResponseStatus(HttpStatus.CREATED)
    ResponseEntity<IssuedCardResponse> issue(@PathVariable UUID id) {
        IssuedCardResponse card = IssuedCardResponse.from(service.issue(id));
        return ResponseEntity.created(URI.create("/api/v1/cards/" + card.id()))
                .cacheControl(CacheControl.noStore())
                .body(card);
    }

    @GetMapping("/accounts/{id}/cards")
    CardListResponse list(@PathVariable UUID id) {
        return CardListResponse.from(service.list(id));
    }

    @GetMapping("/cards/{cardId}")
    CardResponse get(@PathVariable UUID cardId) {
        return CardResponse.from(service.get(cardId));
    }

    @PostMapping("/cards/{cardId}/block")
    CardResponse block(@PathVariable UUID cardId) {
        return CardResponse.from(service.block(cardId));
    }

    @PostMapping("/cards/{cardId}/unblock")
    CardResponse unblock(@PathVariable UUID cardId) {
        return CardResponse.from(service.unblock(cardId));
    }

    @PostMapping("/cards/{cardId}/cancel")
    CardResponse cancel(@PathVariable UUID cardId) {
        return CardResponse.from(service.cancel(cardId));
    }
}
