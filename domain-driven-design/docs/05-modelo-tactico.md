# Modelo táctico

## Modelo

Cada recuadro grande es un contexto. Las flechas entre contextos son solo un id: ningún agregado contiene a otro.

```mermaid
classDiagram
    namespace Clientes {
        class Customer {
            <<raíz>>
            CustomerId id
            IdentityDocument document
            FullName name
            ContactDetails contact
            CustomerStatus status
            suspend()
            reactivate()
            changeContact()
        }
    }
    namespace Cuentas {
        class Account {
            <<raíz>>
            AccountId id
            AccountNumber number
            AccountHolder holder
            Money balance
            DailyOutflow outflow
            Set~FreezeReason~ freezeReasons
            deposit()
            withdraw()
            freeze()
            unfreeze()
            close()
        }
        class Movement {
            <<raíz>>
            MovementType type
            Money amount
            Money balanceAfter
        }
        class FundsTransfer {
            <<servicio>>
            transfer()
        }
        class DailyLimitPolicy {
            <<política>>
            limitFor()
        }
    }
    namespace Tarjetas {
        class Card {
            <<raíz>>
            CardId id
            CardholderName holderName
            CardFingerprint fingerprint
            ExpirationDate expiresOn
            Set~BlockReason~ blockReasons
            block()
            unblock()
            cancel()
        }
    }
    FundsTransfer ..> Account : carga y abona
    Account ..> Movement : crea
    Account ..> DailyLimitPolicy : consulta
    Account ..> Customer : solo por id
    Card ..> Account : solo por id
```

Además de las raíces, hay un servicio de dominio ([`FundsTransfer`](../src/main/java/com/example/bank/accounts/domain/FundsTransfer.java)) y una política ([`DailyLimitPolicy`](../src/main/java/com/example/bank/accounts/domain/DailyLimitPolicy.java)).

## Agregados

| Raíz | Contiene | Qué protege |
|---|---|---|
| [`Customer`](../src/main/java/com/example/bank/customers/domain/Customer.java) | Documento, nombre, contacto y estado | Que el documento sea válido y que no cambien ni él ni el nombre |
| [`Account`](../src/main/java/com/example/bank/accounts/domain/Account.java) | Saldo, motivos de congelamiento y salida del día | El dinero, el estado y el límite diario |
| [`Movement`](../src/main/java/com/example/bank/accounts/domain/Movement.java) | Un cambio de saldo | Que el historial no se modifique. Solo lo crea la cuenta |
| [`Card`](../src/main/java/com/example/bank/cards/domain/Card.java) | Huella, vencimiento y motivos de bloqueo | Que una tarjeta cancelada no vuelva, y que ninguna esté activa con motivos |

### Reglas para diseñar agregados

De *Implementing Domain-Driven Design*, de Vaughn Vernon:

1. **Proteger dentro las reglas que deben cumplirse siempre.** Por eso la salida del día está en la cuenta:
   [decisión 3](decisiones/003-limite-diario-en-la-cuenta.md).
2. **Hacerlos pequeños.** Por eso los movimientos están fuera: [decisión 2](decisiones/002-movimiento-fuera-de-la-cuenta.md).
3. **Referirse a otros solo por su id.** La tarjeta guarda un `accountId`, no una cuenta.
4. **Usar consistencia eventual entre agregados.** Aquí **no se sigue** en la transferencia ni en la suspensión, y se explica por qué en las
   decisiones [4](decisiones/004-transferencia-en-una-transaccion.md) y [5](decisiones/005-eventos-sincronos.md).

## Estados

### Cliente

```mermaid
stateDiagram-v2
    state "Cliente activo" as CA
    state "Cliente suspendido" as CS
    [*] --> CA
    CA --> CS : suspender
    CS --> CA : reactivar
```

### Cuenta

```mermaid
stateDiagram-v2
    [*] --> Activa
    Activa --> Congelada : primer motivo
    Congelada --> Congelada : añadir o quitar otro motivo
    Congelada --> Activa : se quita el último motivo
    Activa --> Cerrada : cerrar con saldo cero
    Cerrada --> [*]
```

### Tarjeta

```mermaid
stateDiagram-v2
    state "Tarjeta activa" as TA
    state "Tarjeta bloqueada" as TB
    state "Tarjeta cancelada" as TC
    [*] --> TA
    TA --> TB : primer motivo
    TB --> TA : se quita el último motivo
    TA --> TC : cancelar o cerrar la cuenta
    TB --> TC : cancelar o cerrar la cuenta
    TC --> [*]
```

El estado de la cuenta y el de la tarjeta **no se guardan**: se deducen de sus motivos y de la fecha de cierre o cancelación. Así no puede
existir una cuenta "activa" con un motivo para estar congelada.

## Eventos

| Evento | Cuándo se publica | Qué provoca |
|---|---|---|
| [`CustomerSuspended`](../src/main/java/com/example/bank/customers/CustomerSuspended.java) | Al suspender a un cliente activo | Cuentas añade `HOLDER_SUSPENDED` a las no cerradas |
| [`CustomerReactivated`](../src/main/java/com/example/bank/customers/CustomerReactivated.java) | Al reactivar a uno suspendido | Cuentas quita `HOLDER_SUSPENDED` |
| [`AccountFrozen`](../src/main/java/com/example/bank/accounts/AccountFrozen.java) | Con el primer motivo | Tarjetas añade `ACCOUNT_FROZEN` a la vigente |
| [`AccountUnfrozen`](../src/main/java/com/example/bank/accounts/AccountUnfrozen.java) | Al quitar el último motivo | Tarjetas quita `ACCOUNT_FROZEN` |
| [`AccountClosed`](../src/main/java/com/example/bank/accounts/AccountClosed.java) | Al cerrar | Tarjetas cancela la vigente |

## Invariantes

Cada una tiene un responsable y al menos un test que falla si se rompe.

| Invariante | Responsable | Test |
|---|---|---|
| I1. El saldo nunca es negativo y es igual a entradas menos salidas | `Account` | [`AccountTest#rejectsDebitsAboveTheBalanceWithoutChangingIt`](../src/test/java/com/example/bank/accounts/domain/AccountTest.java), [`MoneyServiceIT#simultaneousWithdrawalsNeverOverdrawTheAccount`](../src/test/java/com/example/bank/accounts/application/MoneyServiceIT.java), [`ConcurrencyIT#suspendingDuringTransfersNeverDeadlocks`](../src/test/java/com/example/bank/ConcurrencyIT.java) |
| I2. Lo que sale de una cuenta en un día de Lima no supera el límite vigente en cada operación | `Account`, con `DailyOutflow` y `DailyLimitPolicy` | [`DailyLimitTest#allowsExactlyTheLimit`](../src/test/java/com/example/bank/accounts/domain/DailyLimitTest.java), [`DailyLimitTest#startsAgainAtMidnightInLima`](../src/test/java/com/example/bank/accounts/domain/DailyLimitTest.java), [`MoneyServiceIT#simultaneousWithdrawalsNeverExceedTheDailyLimit`](../src/test/java/com/example/bank/accounts/application/MoneyServiceIT.java) |
| I3. De una cuenta congelada o cerrada no sale dinero, y la cerrada tiene saldo 0.00 y ningún movimiento posterior | `Account` | [`AccountStatusTest#aFrozenAccountReportsItsStatusBeforeItsBalance`](../src/test/java/com/example/bank/accounts/domain/AccountStatusTest.java), [`AccountStatusTest#doesNotCloseAnAccountWithMoney`](../src/test/java/com/example/bank/accounts/domain/AccountStatusTest.java), [`AccountStatusTest#aClosedAccountAcceptsNothing`](../src/test/java/com/example/bank/accounts/domain/AccountStatusTest.java), [`ConcurrencyIT#noMoneyLeavesRightAfterTheFreeze`](../src/test/java/com/example/bank/ConcurrencyIT.java) |
| I4. No hay tarjetas activas en cuentas congeladas o cerradas | `CardService`, al recibir los eventos de Cuentas | [`AccountEventsIT#theCardFollowsTheAccountWithoutLosingItsOwnBlock`](../src/test/java/com/example/bank/cards/infrastructure/AccountEventsIT.java), [`ConcurrencyIT#aCardIssuedJustBeforeTheFreezeIsBlocked`](../src/test/java/com/example/bank/ConcurrencyIT.java), [`ConcurrencyIT#aCardIssuedJustBeforeTheClosureIsCancelled`](../src/test/java/com/example/bank/ConcurrencyIT.java) |
| I5. Un cliente suspendido no tiene cuentas activas | `AccountService`, al recibir los eventos de Clientes | [`HolderSuspensionIT#suspendingTwiceFreezesOnce`](../src/test/java/com/example/bank/accounts/infrastructure/HolderSuspensionIT.java), [`ConcurrencyIT#anAccountOpenedJustBeforeTheSuspensionIsFrozen`](../src/test/java/com/example/bank/ConcurrencyIT.java) |
| I6. Una cuenta tiene como máximo una tarjeta vigente | `CardService` y un índice único de la base | [`CardServiceIT#simultaneousIssuesCreateASingleCard`](../src/test/java/com/example/bank/cards/application/CardServiceIT.java), [`CardPersistenceIT#allowsOneOpenCardPerAccount`](../src/test/java/com/example/bank/cards/infrastructure/CardPersistenceIT.java) |
| I7. Ni las respuestas ni el log muestran documento, celular, correo o número de tarjeta completos, salvo el número al emitirla | Respuestas de `web` y `toString()` de cada clase | [`BankApiIT#neverRevealsPersonalDataNorCardNumbers`](../src/test/java/com/example/bank/BankApiIT.java), [`BankApiIT#neverSendsTheCardNumberToTheDatabase`](../src/test/java/com/example/bank/BankApiIT.java) |

I1 a I3 las protege un solo agregado. I4, I5 e I6 afectan a varios: ninguno puede garantizarlas solo, y por eso hacen falta la transacción
común, los bloqueos y las restricciones de la base.

## Detalles del modelo

- **La hora se pide después de bloquear.** Si se pidiera antes, una operación que esperó cerca de medianoche usaría el día equivocado:
  [`ConcurrencyIT#theTimeIsTakenAfterWaiting`](../src/test/java/com/example/bank/ConcurrencyIT.java).
- **Si el reloj se atrasa, el límite no se renueva:** [`DailyLimitTest#aClockThatGoesBackDoesNotStartAgain`](../src/test/java/com/example/bank/accounts/domain/DailyLimitTest.java).
- **Un importe admite 12 cifras enteras; un saldo puede tener más**, porque es la suma de muchos.
- **Sin un límite válido para cada moneda, la aplicación no arranca:** [`DailyLimitConfigurationTest`](../src/test/java/com/example/bank/accounts/infrastructure/DailyLimitConfigurationTest.java).
