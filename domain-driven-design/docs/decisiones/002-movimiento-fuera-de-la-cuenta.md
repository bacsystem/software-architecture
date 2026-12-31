# 2. El movimiento, fuera del agregado de la cuenta

## Contexto

Cada cambio de saldo deja un movimiento. Lo intuitivo sería que la cuenta tuviera una lista de movimientos.

## Alternativas

- **Una colección dentro de [`Account`](../../src/main/java/com/example/bank/accounts/domain/Account.java).** Para retirar 10 soles habría que cargar años de historial, o confiar en una carga parcial que rompe la idea de
  agregado.
- **Un agregado propio.**

## Decisión

[`Movement`](../../src/main/java/com/example/bank/accounts/domain/Movement.java) es su propio agregado, inmutable. Ninguna regla de la cuenta lee el historial, así que no necesita tenerlo dentro. Solo la cuenta
puede crear uno nuevo: `deposit` y `withdraw` lo devuelven, y el servicio lo guarda.

## Consecuencias

- La cuenta siempre se carga con una sola fila.
- Una transacción guarda dos agregados. Se acepta porque el movimiento es la constancia del cambio, y no puede faltar.
- El servicio podría olvidarse de guardarlo. Lo vigila [`MoneyServiceIT#depositsAndWithdraws`](../../src/test/java/com/example/bank/accounts/application/MoneyServiceIT.java).

## Qué la haría cambiar

Una regla que dependiera de los movimientos, como anular uno. Aun así, primero habría que ver si basta con un resumen, como en la
[decisión 3](003-limite-diario-en-la-cuenta.md).
