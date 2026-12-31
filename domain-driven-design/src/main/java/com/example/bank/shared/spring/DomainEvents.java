package com.example.bank.shared.spring;

import com.example.bank.shared.AggregateRoot;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/** Publica los eventos de un agregado ya guardado. Quien los escucha actúa en la misma transacción. */
@Component
public class DomainEvents {

    private final ApplicationEventPublisher publisher;

    DomainEvents(ApplicationEventPublisher publisher) {
        this.publisher = publisher;
    }

    public void publish(AggregateRoot aggregate) {
        aggregate.pullEvents().forEach(publisher::publishEvent);
    }
}
