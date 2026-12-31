# 3. El límite diario, en la cuenta

## Contexto

De una cuenta no pueden salir más de 5000.00 soles al día. ¿Quién lo comprueba?

## Alternativas

- **El servicio de aplicación, sumando los movimientos de hoy.** La regla queda fuera del modelo: cualquier otro camino para sacar dinero podría
  olvidarla. Además, hay que leer el historial en cada retiro.
- **Un agregado "límite" aparte.** Habría que bloquear y guardar dos objetos para proteger una sola regla.
- **La propia cuenta, con un resumen del día.**

## Decisión

La impone [`Account`](../../src/main/java/com/example/bank/accounts/domain/Account.java). Guarda un [`DailyOutflow`](../../src/main/java/com/example/bank/accounts/domain/DailyOutflow.java): el último día con salidas y cuánto salió. Todo el dinero que sale pasa por un único método privado,
que comprueba estado, saldo y límite antes de cambiar nada.

Cuánto es el límite y cuándo empieza el día los dice [`DailyLimitPolicy`](../../src/main/java/com/example/bank/accounts/domain/DailyLimitPolicy.java), que se pasa como parámetro. La cuenta decide **si** cabe; la política,
**cuánto** cabe.

El servicio de aplicación no lo comprueba porque su trabajo es coordinar. Si la regla estuviera ahí, la cuenta no podría garantizar que se cumple.

## Consecuencias

- No se puede sacar dinero sin pasar por el límite.
- Se prueba sin base de datos: [`DailyLimitTest`](../../src/test/java/com/example/bank/accounts/domain/DailyLimitTest.java).
- Bloquear la fila de la cuenta protege a la vez saldo y límite.
- Solo se recuerda un día. Un límite semanal exigiría otro dato.

## Qué la haría cambiar

Un límite por cliente, sumando todas sus cuentas. Ya no cabría en una sola cuenta y necesitaría su propio agregado.
