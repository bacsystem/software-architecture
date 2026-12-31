# Lenguaje ubicuo

Son las mismas palabras al hablar, al documentar y al programar. La documentación está en español y el código en inglés, así que el glosario
fija también la traducción.

Cada palabra tiene un solo significado **dentro de su contexto**. Un test comprueba que cada nombre exista en el contexto indicado:
[`DocumentationTest#everyTermExistsInItsContext`](../src/test/java/com/example/bank/docs/DocumentationTest.java).

## Glosario

| Término | Código | Contexto | Significado |
|---|---|---|---|
| Cliente | `Customer` | Clientes | Persona registrada con su documento |
| Documento de identidad | `IdentityDocument` | Clientes | Tipo y número, válidos entre sí |
| Datos de contacto | `ContactDetails` | Clientes | Celular y correo; lo único que cambia |
| Suspender / reactivar | `suspend` / `reactivate` | Clientes | Impedirle operar temporalmente / revertirlo |
| Cuenta | `Account` | Cuentas | Dinero de un titular en una moneda |
| Solicitante | `Applicant` | Cuentas | El cliente que pide abrir una cuenta; si se abre, pasa a ser su titular |
| Titular | `AccountHolder` | Cuentas | El cliente visto desde la cuenta: id y nombre |
| Dinero | `Money` | Cuentas | Importe con su moneda |
| Movimiento | `Movement` | Cuentas | Registro inmutable de un cambio de saldo |
| Transferencia | `FundsTransfer` | Cuentas | Cargo en una cuenta y abono en otra, juntos |
| Congelar / descongelar | `freeze` / `unfreeze` | Cuentas | Añadir / quitar un motivo que impide sacar dinero |
| Motivo de congelamiento | `FreezeReason` | Cuentas | Titular suspendido o decisión del banco |
| Cerrar | `close` | Cuentas | Terminar la cuenta para siempre |
| Salida del día | `DailyOutflow` | Cuentas | Lo que ya salió hoy de la cuenta |
| Límite diario | `DailyLimitPolicy` | Cuentas | Máximo que puede salir por día, según la moneda |
| Tarjeta | `Card` | Tarjetas | Tarjeta de débito de una cuenta |
| Cuenta vinculada | `LinkedAccount` | Tarjetas | La cuenta vista desde la tarjeta: id, nombre y si está activa |
| Nombre en la tarjeta | `CardholderName` | Tarjetas | El titular visto desde la tarjeta: solo el texto impreso |
| Emitir | `issue` | Tarjetas | Crear la tarjeta y mostrar su número por única vez |
| Bloquear / desbloquear | `block` / `unblock` | Tarjetas | Añadir / quitar un motivo que la inhabilita |
| Motivo de bloqueo | `BlockReason` | Tarjetas | Petición del titular o cuenta congelada |
| Cancelar | `cancel` | Tarjetas | Inhabilitarla para siempre |
| Huella | `CardFingerprint` | Tarjetas | Identifica un número sin guardarlo |
| Tarjeta vigente | `isOpen` | Tarjetas | La que no está cancelada |

## Palabras que no se intercambian

- **Congelar** es solo de cuentas y **bloquear**, solo de tarjetas. "Bloquear una cuenta" no existe en este banco.
- **Cerrar** una cuenta, **cancelar** una tarjeta, **suspender** a un cliente. Las dos primeras son definitivas; la tercera, no.
- **Cliente**, **titular** y **nombre en la tarjeta** son la misma persona vista desde tres contextos.
  Ver [por qué](04-contextos.md#qué-es-un-contexto-acotado).

En la concurrencia, "bloquear una fila" es una palabra técnica de la base de datos. No tiene que ver con bloquear una tarjeta.
