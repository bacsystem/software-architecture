package com.example.bank.cards.web;

import com.example.bank.cards.application.CardAccounts;
import com.example.bank.cards.application.CardService;
import com.example.bank.shared.web.ApiErrors;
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

/** Las respuestas llevan el nombre del titular, y la de emisión el número completo: por eso no-store. */
@RestController
@RequestMapping("/api/v1")
class CardController {

    private final CardService service;

    CardController(CardService service) {
        this.service = service;
    }

    // springdoc no deduce el 201 de ResponseEntity.created; lo toma de @ResponseStatus.
    @PostMapping("/accounts/{id}/cards")
    @ResponseStatus(HttpStatus.CREATED)
    @ApiErrors(notFound = CardAccounts.ACCOUNT_NOT_FOUND,
            rules = {"ACCOUNT_FROZEN", "ACCOUNT_CLOSED", "ACTIVE_CARD_EXISTS"}, locks = true)
    ResponseEntity<IssuedCardResponse> issue(@PathVariable UUID id) {
        IssuedCardResponse card = IssuedCardResponse.from(service.issue(id));
        return ResponseEntity.created(URI.create("/api/v1/cards/" + card.id()))
                .cacheControl(CacheControl.noStore())
                .body(card);
    }

    @GetMapping("/accounts/{id}/cards")
    @ApiErrors(notFound = CardAccounts.ACCOUNT_NOT_FOUND)
    ResponseEntity<CardListResponse> list(@PathVariable UUID id) {
        return uncached(CardListResponse.from(service.list(id)));
    }

    @GetMapping("/cards/{cardId}")
    @ApiErrors(notFound = CardService.CARD_NOT_FOUND)
    ResponseEntity<CardResponse> get(@PathVariable UUID cardId) {
        return uncached(CardResponse.from(service.get(cardId)));
    }

    @PostMapping("/cards/{cardId}/block")
    @ApiErrors(notFound = CardService.CARD_NOT_FOUND, rules = "CARD_CANCELLED", locks = true)
    ResponseEntity<CardResponse> block(@PathVariable UUID cardId) {
        return uncached(CardResponse.from(service.block(cardId)));
    }

    @PostMapping("/cards/{cardId}/unblock")
    @ApiErrors(notFound = CardService.CARD_NOT_FOUND, rules = "CARD_CANCELLED", locks = true)
    ResponseEntity<CardResponse> unblock(@PathVariable UUID cardId) {
        return uncached(CardResponse.from(service.unblock(cardId)));
    }

    @PostMapping("/cards/{cardId}/cancel")
    @ApiErrors(notFound = CardService.CARD_NOT_FOUND, locks = true)
    ResponseEntity<CardResponse> cancel(@PathVariable UUID cardId) {
        return uncached(CardResponse.from(service.cancel(cardId)));
    }

    private static <T> ResponseEntity<T> uncached(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
