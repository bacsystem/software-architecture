# Domain-Driven Design, con el banco como ejemplo

Esta guía explica la teoría de DDD y la aplica al banco de este proyecto. Cada concepto enlaza al código donde se usa y
a los tests que lo comprueban.

## Orden de lectura

| Documento | Qué aprendes |
|---|---|
| [1. Conceptos](01-conceptos.md) | Qué es cada patrón, cómo se dibuja, dónde está en el código y cuándo no usarlo |
| [2. Negocio](02-negocio.md) | Qué hace el banco: reglas y flujos |
| [3. Lenguaje ubicuo](03-lenguaje-ubicuo.md) | Qué significa cada palabra y cómo se llama en el código |
| [4. Contextos](04-contextos.md) | Cómo se divide el problema y cómo se relacionan las partes |
| [5. Modelo táctico](05-modelo-tactico.md) | Agregados, estados y reglas que se cumplen siempre |
| [6. Arquitectura](06-arquitectura.md) | Capas, tablas, API, concurrencia y comparación con la arquitectura por capas |

La primera vez, lee del 2 al 6 y vuelve a las fichas del 1 cuando aparezca un patrón que no conozcas.

## Decisiones

Cada una cuenta qué alternativas había y qué haría cambiarla.

1. [Tres contextos](decisiones/001-tres-contextos.md)
2. [El movimiento, fuera de la cuenta](decisiones/002-movimiento-fuera-de-la-cuenta.md)
3. [El límite diario, en la cuenta](decisiones/003-limite-diario-en-la-cuenta.md)
4. [La transferencia, en una transacción](decisiones/004-transferencia-en-una-transaccion.md)
5. [Eventos síncronos](decisiones/005-eventos-sincronos.md)
6. [Dominio sin JPA](decisiones/006-dominio-sin-jpa.md)
7. [Límites comprobados con Spring Modulith](decisiones/007-limites-con-modulith.md)
8. [Un esquema por contexto](decisiones/008-un-esquema-por-contexto.md)

## Comprueba lo aprendido

Intenta responder sin mirar. Después, busca la respuesta en el documento indicado.

1. ¿Por qué la transferencia no está dentro de una entidad? → [Conceptos](01-conceptos.md#servicio-de-dominio)
2. ¿Qué es una raíz de agregado? → [Conceptos](01-conceptos.md#raíz-de-agregado)
3. ¿Quién impone el límite diario, y por qué no lo hace el servicio de aplicación? →
   [Decisión 3](decisiones/003-limite-diario-en-la-cuenta.md)
4. ¿Cómo se entera Tarjetas de que una cuenta se ha congelado? →
   [Contextos](04-contextos.md#cómo-se-entera-tarjetas-de-un-congelamiento)

## Un recorrido por el código

Para ver todas las piezas juntas, sigue la suspensión de un cliente:

1. [`CustomerController`](../src/main/java/com/example/bank/customers/web/CustomerController.java) recibe `POST /customers/{id}/suspend`.
2. [`CustomerService`](../src/main/java/com/example/bank/customers/application/CustomerService.java) abre la transacción, bloquea al cliente y se lo pide al agregado.
3. [`Customer`](../src/main/java/com/example/bank/customers/domain/Customer.java) cambia de estado y anota el evento [`CustomerSuspended`](../src/main/java/com/example/bank/customers/CustomerSuspended.java).
4. [`CustomerEventsListener`](../src/main/java/com/example/bank/accounts/infrastructure/CustomerEventsListener.java), ya en Cuentas, lo recibe y pide congelar sus cuentas.
5. [`Account`](../src/main/java/com/example/bank/accounts/domain/Account.java) añade el motivo y anota [`AccountFrozen`](../src/main/java/com/example/bank/accounts/AccountFrozen.java).
6. [`AccountEventsListener`](../src/main/java/com/example/bank/cards/infrastructure/AccountEventsListener.java), en Tarjetas, bloquea la tarjeta: [`Card`](../src/main/java/com/example/bank/cards/domain/Card.java).
7. Si algo falla, no cambia nada: [`FailureIT#aFailedSuspensionChangesNothing`](../src/test/java/com/example/bank/FailureIT.java).
