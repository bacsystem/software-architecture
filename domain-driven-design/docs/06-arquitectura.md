# Arquitectura

## Estructura

```text
com.example.bank
├── customers/           eventos, CustomerDirectory y CustomerSummary: lo único público
│   ├── web/             controladores y formato de peticiones y respuestas
│   ├── application/     casos de uso y transacciones
│   ├── domain/          agregado, objetos de valor e interfaz del repositorio
│   └── infrastructure/  tablas, bloqueos y consulta publicada
├── accounts/            igual; infrastructure traduce además lo que llega de Clientes
├── cards/               igual, pero no publica nada
└── shared/              solo técnico: clases base, reloj, publicación de eventos y errores HTTP
```

Primero se divide por contexto y después por capa. Así, al abrir la carpeta se ve qué hace el banco, no qué herramientas usa.

## Capas

```mermaid
flowchart TD
    W["web"] --> A["application"]
    W --> D
    A --> D["domain"]
    I["infrastructure"] --> D
    I --> A
```

Las flechas son dependencias. Todas acaban en `domain`, que no depende de ninguna otra capa.

| Capa | Qué hace | Qué no hace |
|---|---|---|
| `web` | Valida el formato y convierte entre JSON y objetos de valor | Decidir reglas |
| `application` | Abre la transacción, bloquea, llama al dominio, guarda y publica | Conocer HTTP o tablas |
| `domain` | Las reglas, en Java puro | Saber que existe Spring o una base de datos |
| `infrastructure` | Implementa lo que piden las otras capas: tablas, traducciones, huella | Decidir reglas |

Lo vigilan [`ArchitectureTest#theDomainIsPlainJava`](../src/test/java/com/example/bank/ArchitectureTest.java) y [`ArchitectureTest#useCasesDoNotKnowTheOuterLayers`](../src/test/java/com/example/bank/ArchitectureTest.java). Los límites entre contextos tienen
[sus propios tests](04-contextos.md#quién-vigila-el-mapa).

Los listados son consultas simples que usan el mismo modelo. Si crecieran, convendría separarlos: ahí empieza CQRS.

## Datos

Una base, `bank_ddd`, con un esquema por contexto.

```mermaid
erDiagram
    CUSTOMER {
        uuid id PK
        varchar document_type
        varchar document_number
        varchar first_names
        varchar last_names
        varchar phone
        varchar email
        varchar status
        timestamptz created_at
    }
    ACCOUNT {
        uuid id PK
        varchar account_number UK
        uuid holder_id "sin clave foránea"
        varchar holder_name
        varchar currency
        numeric balance
        varchar_array freeze_reasons
        date outflow_day
        numeric outflow_amount
        timestamptz closed_at
        timestamptz created_at
    }
    MOVEMENT {
        bigint id PK
        uuid account_id FK
        varchar type
        numeric amount
        numeric balance_after
        uuid transfer_id
        timestamptz created_at
    }
    CARD {
        uuid id PK
        uuid account_id "sin clave foránea"
        varchar holder_name
        varchar last_four
        varchar number_fingerprint UK
        date expires_on
        varchar_array block_reasons
        timestamptz cancelled_at
        timestamptz created_at
    }
    ACCOUNT ||--o{ MOVEMENT : registra
```

- **Ninguna clave foránea cruza de un esquema a otro.** `holder_id` y `account_id` de la tarjeta son ids sueltos:
  [decisión 8](decisiones/008-un-esquema-por-contexto.md).
- El nombre del titular se copia en la cuenta y en la tarjeta. Es posible porque el nombre de un cliente no cambia.
- La base repite las reglas más graves: saldo no negativo, documento único, una tarjeta vigente por cuenta, y una cuenta cerrada sin saldo ni
  motivos.
- Los motivos son un `varchar[]` en la propia fila. En otra tabla, una operación que esperó un bloqueo podría leer motivos antiguos.

Las migraciones están en `src/main/resources/db/migration`, una por contexto.

## API

Todas las rutas empiezan por `/api/v1`. El detalle está en Swagger UI, con la API en marcha.

| Contexto | Rutas |
|---|---|
| Clientes | `POST /customers`, `GET /customers/{id}`, `PUT /customers/{id}/contact`, `POST /customers/{id}/suspend`, `POST /customers/{id}/reactivate` |
| Cuentas | `POST /accounts`, `GET /accounts/{id}`, `GET /customers/{id}/accounts`, `POST /accounts/{id}/freeze`, `/unfreeze` y `/close`, `POST /accounts/{id}/deposits` y `/withdrawals`, `GET /accounts/{id}/movements`, `POST /transfers` |
| Tarjetas | `POST` y `GET /accounts/{id}/cards`, `GET /cards/{cardId}`, `POST /cards/{cardId}/block`, `/unblock` y `/cancel` |

La ruta no decide el contexto: `GET /customers/{id}/accounts` pertenece a Cuentas, porque devuelve cuentas.

### Errores

Todos usan `application/problem+json`, y los de esta tabla llevan un `code` estable. La comprueba
[`DocumentationIT#theErrorTableMatchesTheApi`](../src/test/java/com/example/bank/docs/DocumentationIT.java).

| Código | HTTP | Cuándo |
|---|---|---|
| `VALIDATION_ERROR` | 400 | La petición está mal formada |
| `CUSTOMER_NOT_FOUND` | 404 | No existe el cliente |
| `ACCOUNT_NOT_FOUND` | 404 | No existe la cuenta |
| `CARD_NOT_FOUND` | 404 | No existe la tarjeta |
| `CUSTOMER_ALREADY_EXISTS` | 422 | Ya hay un cliente con ese documento |
| `CUSTOMER_SUSPENDED` | 422 | Abrir una cuenta a un cliente suspendido |
| `ACCOUNT_FROZEN` | 422 | Sacar dinero de una cuenta congelada, emitirle una tarjeta o cerrarla |
| `ACCOUNT_CLOSED` | 422 | Operar con una cuenta cerrada, salvo consultarla o volver a cerrarla |
| `ACCOUNT_NOT_EMPTY` | 422 | Cerrar una cuenta con saldo |
| `INSUFFICIENT_FUNDS` | 422 | El saldo no alcanza |
| `DAILY_LIMIT_EXCEEDED` | 422 | La operación supera el límite del día |
| `CURRENCY_MISMATCH` | 422 | Transferir entre cuentas de monedas distintas |
| `SAME_ACCOUNT_TRANSFER` | 422 | Transferir a la misma cuenta |
| `ACTIVE_CARD_EXISTS` | 422 | La cuenta ya tiene una tarjeta vigente |
| `CARD_CANCELLED` | 422 | Bloquear o desbloquear una tarjeta cancelada |
| `TEMPORARILY_UNAVAILABLE` | 503 | Otra operación tenía bloqueados los datos, o no había conexión libre con la base. No cambió nada y se puede reintentar |

Un fallo inesperado responde `500` con el código `INTERNAL_ERROR`, sin detalles. Los errores propios de HTTP, como una ruta que no existe (`404`), un
método no permitido (`405`) o un formato no admitido (`415`), no llevan `code`.

## Concurrencia

### Reglas

1. Para modificar algo, la **primera** lectura ya bloquea su fila (`SELECT … FOR UPDATE`). La segunda operación espera y lee el dato actualizado.
2. El orden es siempre cliente → cuentas → tarjetas. Si dos operaciones bloquean en el mismo orden, no pueden quedarse esperándose
   mutuamente (*interbloqueo*).
3. Varias cuentas se bloquean con una sola consulta, ordenada por la base. No se ordenan en Java, porque Java y PostgreSQL ordenan los UUID de
   forma distinta.
4. Si algo falla, se revierte todo, también lo que hicieron los otros contextos.
5. Cada bloqueo se espera 5 segundos como máximo; después se responde `503`:
   [`LockTimeoutIT#asksToRetryWhenTheAccountStaysLocked`](../src/test/java/com/example/bank/LockTimeoutIT.java). La espera total puede ser mayor si la operación necesita varios bloqueos o si antes
   tuvo que esperar una conexión libre: [`LockTimeoutIT#asksToRetryWhenNoConnectionIsFree`](../src/test/java/com/example/bank/LockTimeoutIT.java).

### Qué pasa si coinciden

| A la vez | Resultado | Test |
|---|---|---|
| Varios retiros de una cuenta | Se atienden de uno en uno | [`MoneyServiceIT#simultaneousWithdrawalsNeverOverdrawTheAccount`](../src/test/java/com/example/bank/accounts/application/MoneyServiceIT.java) |
| Transferencias A→B y B→A | Terminan las dos | [`MoneyServiceIT#crossedTransfersFinishWithoutDeadlockAndKeepTheTotal`](../src/test/java/com/example/bank/accounts/application/MoneyServiceIT.java) |
| Abrir una cuenta y suspender | Si abre primero, la cuenta nueva también se congela | [`ConcurrencyIT#anAccountOpenedJustBeforeTheSuspensionIsFrozen`](../src/test/java/com/example/bank/ConcurrencyIT.java) |
| Suspender y abrir una cuenta | Se rechaza la apertura | [`ConcurrencyIT#noAccountIsOpenedRightAfterTheSuspension`](../src/test/java/com/example/bank/ConcurrencyIT.java) |
| Emitir una tarjeta y congelar | Si emite primero, la tarjeta se bloquea | [`ConcurrencyIT#aCardIssuedJustBeforeTheFreezeIsBlocked`](../src/test/java/com/example/bank/ConcurrencyIT.java) |
| Emitir una tarjeta y cerrar | Si emite primero, la tarjeta se cancela | [`ConcurrencyIT#aCardIssuedJustBeforeTheClosureIsCancelled`](../src/test/java/com/example/bank/ConcurrencyIT.java) |
| Varias emisiones para una cuenta | Se crea una sola tarjeta | [`CardServiceIT#simultaneousIssuesCreateASingleCard`](../src/test/java/com/example/bank/cards/application/CardServiceIT.java) |
| Cambiar el contacto y suspender | Se aplican los dos cambios | [`ConcurrencyIT#changingTheContactDoesNotUndoTheSuspension`](../src/test/java/com/example/bank/ConcurrencyIT.java) |
| Desbloquear la tarjeta y congelar la cuenta | Cada uno toca su motivo | [`ConcurrencyIT#unblockingACardDoesNotUndoTheFreeze`](../src/test/java/com/example/bank/ConcurrencyIT.java) |
| Suspender durante transferencias | Nadie se queda esperando para siempre, y no se pierde dinero | [`ConcurrencyIT#suspendingDuringTransfersNeverDeadlocks`](../src/test/java/com/example/bank/ConcurrencyIT.java) |

Así se ve la primera de las carreras con otro contexto. La apertura llegó antes, y la suspensión espera para no dejarse ninguna cuenta:

```mermaid
sequenceDiagram
    participant A as Abrir cuenta
    participant BD as PostgreSQL
    participant S as Suspender cliente
    A->>BD: Lee al cliente con FOR SHARE
    S->>BD: Pide al cliente con FOR UPDATE
    Note over S,BD: Espera a que termine la apertura
    A->>BD: Guarda la cuenta y confirma
    BD-->>S: Cliente bloqueado
    S->>BD: Bloquea sus cuentas, también la nueva
    S->>BD: Las congela y confirma
```

Las secuencias de cada caso de uso están en [Flujos](02-negocio.md#flujos).

Abrir una cuenta bloquea al cliente en modo compartido (`FOR SHARE`): varias aperturas pueden ir a la vez, pero ninguna a la vez que una
suspensión.

### Si algo falla a medias

[`FailureIT`](../src/test/java/com/example/bank/FailureIT.java) provoca un error en Tarjetas al suspender, congelar y cerrar, y comprueba que nada cambia en ningún contexto.
[`MoneyServiceIT#failedCreditLeavesNoTrace`](../src/test/java/com/example/bank/accounts/application/MoneyServiceIT.java) hace lo mismo al abonar una transferencia.

## Comparación con la arquitectura por capas

El proyecto `layered-architecture` es el mismo banco con menos reglas, organizado por capas: `web`, `application` y `domain`.

| Regla o pieza | Por capas | Con DDD |
|---|---|---|
| Primera división del código | Por capa técnica | Por contexto del negocio, y dentro por capa |
| El saldo no es negativo | En `Account`, que es también la entidad JPA | En [`Account`](../src/main/java/com/example/bank/accounts/domain/Account.java), sin JPA |
| Misma moneda y cuentas distintas al transferir | En `MoneyService`, un servicio de aplicación | En [`FundsTransfer`](../src/main/java/com/example/bank/accounts/domain/FundsTransfer.java), un servicio de dominio |
| Importe y moneda | `BigDecimal` y `Currency` por separado. `Money` solo valida | [`Money`](../src/main/java/com/example/bank/accounts/domain/Money.java) los une y no deja mezclarlos |
| Documento, celular y correo | Textos en `Customer`, con validadores aparte | Objetos de valor que no pueden ser inválidos, como [`IdentityDocument`](../src/main/java/com/example/bank/customers/domain/IdentityDocument.java) |
| Quién conoce al cliente | `Account` recibe un `Customer` completo | [`Account`](../src/main/java/com/example/bank/accounts/domain/Account.java) recibe un [`Applicant`](../src/main/java/com/example/bank/accounts/domain/Applicant.java): titular y si está suspendido |
| Quién conoce la cuenta | `Card` recibe una `Account` completa | [`Card`](../src/main/java/com/example/bank/cards/domain/Card.java) recibe una [`LinkedAccount`](../src/main/java/com/example/bank/cards/domain/LinkedAccount.java) |
| Estado de la tarjeta | Una columna que se modifica | Se deduce de los motivos: varios pueden coexistir |
| Avisar a otra parte | No existe; se llamaría a otro servicio | Eventos de dominio |
| Base de datos | Un esquema, con claves foráneas entre todas las tablas | Un esquema por contexto, sin claves foráneas entre ellos |
| Impedir dependencias indebidas | Costumbre y revisión | Un test |

**Qué se gana.** Las reglas se leen y se prueban sin infraestructura. Un cambio en Clientes no llega a Cuentas. Las palabras del negocio
están en el código. Y dividir en servicios más adelante es más fácil, porque los límites ya existen.

**Qué se paga.** Más clases: cada agregado tiene además su entidad JPA y su conversión. Hay que traducir entre contextos, y entender el proyecto exige
conocer los patrones.

**Cuál elegir.** Con las reglas del proyecto por capas, aquella arquitectura es suficiente. DDD empieza a compensar con las de este: motivos que
coexisten, efectos entre partes y un límite que hay que proteger de operaciones simultáneas.
