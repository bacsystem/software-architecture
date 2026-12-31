# 8. Un esquema por contexto

## Contexto

Los tres contextos guardan sus datos en PostgreSQL. Si comparten tablas, comparten modelo, aunque el código esté separado.

## Alternativas

- **Un esquema común con claves foráneas.** La base garantiza que toda cuenta tenga un cliente. A cambio, cambiar la tabla de clientes afecta a las cuentas.
- **Una base por contexto.** Separación total, pero sin transacción común.
- **Una base con un esquema por contexto.**

## Decisión

Un esquema por contexto, `customers`, `accounts` y `cards`, sin claves foráneas entre ellos. Cada contexto solo lee y escribe el suyo, y guarda de los
demás únicamente el id. Lo comprueban [`SchemaBoundariesIT`](../../src/test/java/com/example/bank/SchemaBoundariesIT.java), en las tablas, y
[`ArchitectureTest#queriesOnlyNameTheirOwnTables`](../../src/test/java/com/example/bank/ArchitectureTest.java), en las consultas.

## Consecuencias

- Se conserva la transacción única, que necesitan las decisiones [4](004-transferencia-en-una-transaccion.md) y [5](005-eventos-sincronos.md).
- Cada contexto puede cambiar sus tablas sin avisar.
- La base ya no impide insertar a mano una cuenta de un cliente que no existe. Esa garantía la da la aplicación, que pregunta a Clientes antes de
  abrirla.
- No se pueden unir tablas de dos contextos en una consulta. Por eso el nombre del titular se copia.

## Qué la haría cambiar

Pasar a microservicios: cada esquema se convertiría en una base, y habría que sustituir los bloqueos entre contextos.
