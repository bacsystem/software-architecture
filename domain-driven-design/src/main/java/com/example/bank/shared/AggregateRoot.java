package com.example.bank.shared;

import java.util.ArrayList;
import java.util.List;

/** Raíz de un agregado. Anota los hechos del negocio que otros contextos deben conocer. */
public abstract class AggregateRoot {

    private final List<Object> events = new ArrayList<>();

    protected final void register(Object event) {
        events.add(event);
    }

    /** Entrega los eventos pendientes y los olvida: cada uno se publica una sola vez. */
    public final List<Object> pullEvents() {
        List<Object> pending = List.copyOf(events);
        events.clear();
        return pending;
    }
}
