# Domain-Driven Design aplicado al banco

## Qué hace

Lleva el sistema bancario actual (clientes, cuentas, movimientos, transferencias y tarjetas) a
Domain-Driven Design, en `./domain-driven-design`. Primero se diseña: conceptos, lenguaje ubicuo,
contextos acotados, mapa de contextos y diagramas en Mermaid. Después se implementa.

El negocio se puede ampliar si DDD lo necesita. Reglas propuestas, que el diseño confirmará,
cambiará o descartará:

- Estado de la cuenta: activa, congelada o cerrada.
- Límite diario de retiros y transferencias por cuenta.
- Suspender a un cliente congela sus cuentas y bloquea sus tarjetas.

La API puede cambiar respecto a la actual. El proyecto tiene su propia colección de Postman.

## Quién lo usa

El autor del repositorio, para aprender arquitectura de software.

## Para qué

Entender, conocer y aplicar los patrones de forma correcta: su teoría, cómo se representan y cómo
se estructuran. Es la primera de varias arquitecturas sobre el mismo banco, para compararlas.

## Qué no incluye

- CQRS, arquitectura basada en eventos, microservicios y hexagonal: cada una tendrá su propio
  diseño y su propia carpeta.
- Cambios en el código original, que se conserva en `./layered-architecture`.
