# 1. Tres contextos: Clientes, Cuentas y Tarjetas

## Contexto

El banco registra personas, mueve dinero y emite tarjetas. Hay que decidir dónde poner los límites. Pocos mezclan modelos; demasiados obligan a
coordinar lo que debería ir junto.

## Alternativas

- **Uno solo.** Es lo más simple, pero "cliente" tendría que servir para todo.
- **Cuatro, con Transferencias aparte.** Parece ordenado, pero transferir cambia el saldo de dos cuentas. El límite partiría en dos la regla más
  importante.
- **Tres.**

## Decisión

Tres. En cada uno, la persona significa algo distinto: [`Customer`](../../src/main/java/com/example/bank/customers/domain/Customer.java), [`AccountHolder`](../../src/main/java/com/example/bank/accounts/domain/AccountHolder.java) y [`CardholderName`](../../src/main/java/com/example/bank/cards/domain/CardholderName.java). Y cambian por motivos diferentes:
identidad, dinero y plásticos. Las transferencias se quedan en Cuentas.

## Consecuencias

- Hay que traducir entre contextos, con dos clases en cada consumidor.
- Una suspensión recorre los tres, así que hace falta coordinarla: [decisión 5](005-eventos-sincronos.md).
- Tarjetas no conoce a Clientes, y puede cambiar sin mirarlo.

## Qué la haría cambiar

Transferencias a otros bancos: tendrían estados, esperas y rechazos propios, y merecerían su contexto.
