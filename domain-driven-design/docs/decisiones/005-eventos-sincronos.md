# 5. Eventos síncronos, en la misma transacción

## Contexto

Suspender a un cliente congela sus cuentas, y congelar una cuenta bloquea su tarjeta. Los contextos se avisan con eventos. Hay que decidir cuándo se
atienden.

## Alternativas

- **Después de confirmar.** Cada contexto cambia en su propia transacción. Es la consistencia eventual que recomienda DDD entre agregados. Pero,
  durante un momento, el cliente estaría suspendido y aún podría retirar. Además, un evento se puede perder, repetir o desordenar, y evitarlo exige
  *outbox*, reintentos e idempotencia.
- **Una llamada directa entre servicios.** Es simple, pero Cuentas tendría que conocer a Tarjetas.
- **Eventos atendidos en la misma transacción.**

## Decisión

La tercera. Se publican con `ApplicationEventPublisher` y se reciben con `@EventListener`, que Spring ejecuta en el momento. Se evitan
`@TransactionalEventListener` y `@ApplicationModuleListener`, porque actúan después de confirmar.

El agregado anota sus eventos y [`DomainEvents`](../../src/main/java/com/example/bank/shared/spring/DomainEvents.java) los publica cuando el servicio ya lo ha guardado.

## Consecuencias

- Al responder "suspendido", ya no puede salir dinero de ninguna de sus cuentas.
- Si algo falla, no cambia nada: [`FailureIT`](../../src/test/java/com/example/bank/FailureIT.java). No hay eventos perdidos.
- A cambio, **un fallo en Tarjetas impide congelar la cuenta**. Los contextos están separados en el código, pero no al ejecutarse.
- Suspender tarda más cuantas más cuentas tenga el cliente.

## Qué la haría cambiar

Un contexto que se despliegue por separado, o un aviso que pueda llegar tarde, como enviar un correo. Es el terreno de la arquitectura basada en
eventos.
