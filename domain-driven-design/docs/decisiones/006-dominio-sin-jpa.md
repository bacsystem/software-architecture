# 6. Dominio sin JPA

## Contexto

Los agregados se guardan con JPA. Se puede anotar la propia clase del dominio o tener otra para la tabla. DDD no obliga a ninguna de las dos.

## Alternativas

- **Una sola clase, con anotaciones.** Menos código. A cambio, JPA pide un constructor vacío y campos modificables, y sus detalles se mezclan con las
  reglas.
- **Dos clases:** el agregado y la entidad JPA.

## Decisión

Dos clases. [`Account`](../../src/main/java/com/example/bank/accounts/domain/Account.java) tiene las reglas y [`AccountEntity`](../../src/main/java/com/example/bank/accounts/infrastructure/AccountEntity.java), las columnas, con dos conversiones: `from` y `toDomain`. El objetivo del proyecto es aprender, y así se ve
con claridad qué es negocio y qué es técnica.

## Consecuencias

- Las reglas se prueban en milisegundos, sin Spring ni Docker.
- Los objetos de valor no se adaptan a JPA.
- Hay más código, y al añadir un campo hay que acordarse de las conversiones. Si se olvida, falla un test de ida y vuelta, como
  [`AccountPersistenceIT#keepsEveryFieldOfAFrozenAccount`](../../src/test/java/com/example/bank/accounts/infrastructure/AccountPersistenceIT.java).
- Los cambios no se guardan solos: el servicio tiene que llamar a `save`.

## Qué la haría cambiar

Un modelo casi sin reglas, en el que las dos clases serían iguales.
