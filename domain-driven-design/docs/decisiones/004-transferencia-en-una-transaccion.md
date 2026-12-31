# 4. La transferencia, en una sola transacción

## Contexto

Una transferencia modifica dos cuentas, que son dos agregados. La recomendación de DDD es modificar uno por transacción y poner de acuerdo a los
demás después.

## Alternativas

- **Una saga.** Se carga el origen, se publica un evento y otra transacción abona el destino. Si el destino falla, hay que devolver el dinero. Mientras
  tanto, el dinero está "en camino".
- **Una transacción con las dos cuentas.**

## Decisión

Una transacción. Es una **excepción consciente** a la regla. Las dos cuentas están en la misma base y en el mismo contexto, y al negocio le importa que
el dinero nunca esté en camino. La regla está en [`FundsTransfer`](../../src/main/java/com/example/bank/accounts/domain/FundsTransfer.java), y [`MoneyService`](../../src/main/java/com/example/bank/accounts/application/MoneyService.java) bloquea, guarda y confirma.

No hay un agregado `Transfer`: una transferencia es un id común a dos movimientos, y no tiene estados ni reglas propias.

## Consecuencias

- O cambian las dos cuentas o ninguna: [`MoneyServiceIT#failedCreditLeavesNoTrace`](../../src/test/java/com/example/bank/accounts/application/MoneyServiceIT.java).
- Hay que bloquear las dos filas, siempre en el mismo orden:
  [`MoneyServiceIT#crossedTransfersFinishWithoutDeadlockAndKeepTheTotal`](../../src/test/java/com/example/bank/accounts/application/MoneyServiceIT.java).
- Una cuenta que reciba muchísimas transferencias a la vez las atendería de una en una.

## Qué la haría cambiar

Enviar dinero a otros bancos, o repartir las cuentas en varias bases. Entonces no habría una transacción común, y la saga sería necesaria.
