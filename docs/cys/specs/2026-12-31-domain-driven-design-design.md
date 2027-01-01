# Domain-Driven Design aplicado al banco: diseño

**Source:** docs/cys/ideas/domain-driven-design.md

- Fecha: 2026-12-31
- Rama de integración: `feature/domain-driven-design` (base: `develop`)
- Reglas que se conservan: las de los specs `2026-12-27-api-cuenta-bancaria-design.md`,
  `2026-12-27-emision-tarjetas-design.md` y `2026-12-30-clientes-design.md`, salvo lo que
  este documento cambia
- Versión prevista: `0.1.0` del proyecto `domain-driven-design`

## 1. Objetivo

Reimplementar el banco con Domain-Driven Design en `./domain-driven-design`, como proyecto
independiente, para entender, conocer y aplicar sus patrones: la teoría, cómo se representan y cómo
se estructuran. Es la primera de varias arquitecturas sobre el mismo banco.

Se considera logrado cuando:

- Cada patrón aplicado está explicado, dibujado y enlazado al código real.
- Los límites entre contextos los comprueba un test, no solo un diagrama.
- Las reglas de negocio se prueban sin Spring, sin Docker y sin base de datos.
- `./mvnw verify` termina en verde en los dos proyectos.

### Fuera de alcance

- CQRS, arquitectura basada en eventos, microservicios y hexagonal: tendrán su propio diseño.
- Pago con tarjeta, intereses, comisiones, cambio de moneda y autenticación.
- Reverso de operaciones ya confirmadas y clave de idempotencia (sección 14).
- Migrar datos del proyecto original: este empieza con una base vacía.

## 2. Estructura del repositorio

```text
software-architecture/
├── README.md                 índice de arquitecturas
├── docs/cys/                 ideas, diseños y planes de todo el repo
├── layered-architecture/     proyecto actual, sin cambios de comportamiento
└── domain-driven-design/     proyecto nuevo e independiente
```

- El proyecto actual se mueve con `git mv`: `src`, `pom.xml`, `mvnw`, `mvnw.cmd`, `.mvn`,
  `compose.yaml`, `postman`, `README.md` y `CHANGELOG.md`. Es el primer paso, y su
  `./mvnw verify` tiene que terminar en verde antes de empezar con DDD.
- El `.gitignore` de la raíz sirve para todas las carpetas.
- El código del proyecto actual se copia y se adapta cuando sirve. Ningún proyecto depende del otro para
  compilar, probarse o ejecutarse.
- Cada proyecto tiene su versión y su `CHANGELOG.md`. Los tags existentes (`v0.1.0` a `v0.2.3`)
  son del proyecto por capas; los de DDD llevan prefijo: `ddd-v0.1.0`.
- El `README.md` de la raíz lista cada arquitectura disponible con su carpeta, su documentación
  y su colección de Postman. No anuncia las que aún no existen.

### Qué se reutiliza del código actual

| Qué se hace | Clases |
|---|---|
| Copiar casi igual | `CardNumber`, `DocumentType`, `Currency`, cálculo de la huella, validadores web, `MalformedJsonModule`, generador de Postman |
| Copiar y adaptar | `Account`, `Card`, `Customer`, `Movement`, servicios, controladores, migraciones y la mayoría de los tests |
| Transformar en objetos de valor | `Money` (importe y moneda) y `PersonalData` (documento, celular y correo) |
| Escribir de cero | Eventos, `FundsTransfer`, `DailyLimitPolicy`, consultas entre contextos y tests de límites |
| No llevar | `LegacyAccountIT` y lo relacionado con cuentas sin cliente |

## 3. Negocio

### Reglas nuevas

1. **Estado de la cuenta**
   - *Activa:* opera con normalidad.
   - *Congelada:* recibe dinero, pero no permite sacarlo ni emitir tarjetas.
   - *Cerrada:* definitivo; no admite ninguna operación, tampoco recibir dinero. Cerrar exige
     estar activa y con saldo cero, y cancela la tarjeta vigente.
2. **Motivos de congelamiento:** `HOLDER_SUSPENDED` (titular suspendido) y `BANK_ORDER` (decisión
   del banco). Pueden coexistir. La cuenta vuelve a estar activa cuando no queda ninguno.
3. **Límite diario de salida:** retiros más transferencias enviadas, por cuenta y día.
   - 5000.00 PEN y 1500.00 USD, configurables. Llegar justo al límite se acepta.
   - El día va de 00:00 a 24:00 en `America/Lima`.
   - Transferir entre cuentas propias también consume. Las operaciones rechazadas no consumen.
   - Si se cambia la configuración, lo ya usado hoy se compara con el valor nuevo.
4. **Suspender un cliente:** no puede abrir cuentas, y sus cuentas no cerradas se congelan. Puede
   consultarse, cambiar su contacto y listar sus cuentas.
5. **Reactivar un cliente:** quita solo el motivo `HOLDER_SUSPENDED` de sus cuentas.
6. **Bloqueo de tarjetas:** congelar una cuenta, por cualquier motivo, bloquea su tarjeta vigente.
   Los motivos son `ACCOUNT_FROZEN` y `CARDHOLDER_REQUEST`, y pueden coexistir. Desbloquear quita
   solo `CARDHOLDER_REQUEST`.
7. **Repetir una acción de estado** responde `200` y no cambia nada: suspender, reactivar,
   congelar, descongelar, cerrar, bloquear, desbloquear y cancelar.

### Reglas que cambian

- Desaparecen las cuentas antiguas sin cliente: toda cuenta tiene titular.

### Flujo de un retiro

```mermaid
flowchart TD
    A["Retirar importe"] --> B["Bloquear la cuenta"]
    B --> C{"¿Existe?"}
    C -->|no| E1["404 ACCOUNT_NOT_FOUND"]
    C -->|sí| D{"¿Estado?"}
    D -->|cerrada| E2["422 ACCOUNT_CLOSED"]
    D -->|congelada| E3["422 ACCOUNT_FROZEN"]
    D -->|activa| F{"¿Alcanza el saldo?"}
    F -->|no| E4["422 INSUFFICIENT_FUNDS"]
    F -->|sí| G{"¿Cabe en el límite de hoy?"}
    G -->|no| E5["422 DAILY_LIMIT_EXCEEDED"]
    G -->|sí| H["Restar saldo, sumar al uso de hoy y guardar el movimiento"]
```

## 4. Lenguaje ubicuo

Documentación en español y código en inglés. Una palabra tiene un solo significado dentro de su contexto.

| Término | Código | Contexto | Significado |
|---|---|---|---|
| Cliente | `Customer` | Clientes | Persona registrada con su documento |
| Documento de identidad | `IdentityDocument` | Clientes | Tipo y número, válidos entre sí |
| Datos de contacto | `ContactDetails` | Clientes | Celular y correo; lo único que cambia |
| Suspender / reactivar | `suspend` / `reactivate` | Clientes | Impedirle operar temporalmente / revertirlo |
| Cuenta | `Account` | Cuentas | Dinero de un titular en una moneda |
| Titular | `AccountHolder` | Cuentas | El cliente visto desde la cuenta: id y nombre |
| Dinero | `Money` | Cuentas | Importe con su moneda |
| Movimiento | `Movement` | Cuentas | Registro inmutable de un cambio de saldo |
| Transferencia | `FundsTransfer` | Cuentas | Cargo en una cuenta y abono en otra, juntos |
| Congelar / descongelar | `freeze` / `unfreeze` | Cuentas | Añadir / quitar un motivo que impide sacar dinero |
| Cerrar | `close` | Cuentas | Terminar la cuenta para siempre |
| Salida del día | `DailyOutflow` | Cuentas | Lo que ya salió hoy de la cuenta |
| Límite diario | `DailyLimitPolicy` | Cuentas | Máximo que puede salir por día, según la moneda |
| Tarjeta | `Card` | Tarjetas | Tarjeta de débito de una cuenta |
| Bloquear / desbloquear | `block` / `unblock` | Tarjetas | Añadir / quitar un motivo que la inhabilita |
| Cancelar | `cancel` | Tarjetas | Inhabilitarla para siempre |
| Huella | `CardFingerprint` | Tarjetas | Identifica un número sin guardarlo |
| Tarjeta vigente | `isOpen` | Tarjetas | La que no está cancelada |

"Congelar" es solo de cuentas y "bloquear", solo de tarjetas.

## 5. Subdominios y contextos acotados

| Contexto | Subdominio | Responsabilidad |
|---|---|---|
| Cuentas (`accounts`) | Principal (*core*) | Proteger el dinero: saldo, movimientos, transferencias, estado y límite |
| Clientes (`customers`) | De soporte | Quién es la persona y si puede operar |
| Tarjetas (`cards`) | De soporte | Emisión y estado de las tarjetas |

Las transferencias son parte de Cuentas: separarlas partiría la protección del saldo.
No hay subdominio genérico; la autenticación lo sería, y queda fuera.

### Qué es un contexto acotado

Es un límite dentro del cual cada palabra tiene **un solo significado** y existe un único modelo. Fuera de él, la misma
palabra puede significar otra cosa. La misma persona se ve distinta en cada uno:

| Contexto | Cómo la llama | Qué le importa |
|---|---|---|
| Clientes | Cliente | Documento, celular, correo y si está suspendida |
| Cuentas | Titular | Su id y su nombre |
| Tarjetas | Nombre en la tarjeta | Solo el texto impreso |

**Sin contextos** habría una única clase `Cliente` para todo, y un cambio pedido por Tarjetas podría romper Cuentas.

**Cómo se reconoce un límite:** una palabra cambia de significado, las reglas son distintas o las partes cambian por
motivos diferentes.

**Con qué no confundirlo:**

- No es un microservicio: aquí hay tres contextos en una sola aplicación.
- No es un subdominio: ese es una parte del problema, y el contexto, de la solución.
- No es solo una carpeta: si `cards` usara clases internas de `accounts`, no habría límite.

### Diagrama de contextos acotados

Cada recuadro es un límite, con su lenguaje y sus datos. La misma persona tiene un modelo distinto en cada uno.

```mermaid
flowchart TB
    subgraph CL["Contexto Clientes · subdominio de soporte"]
        direction TB
        CL1["<b>Cliente</b><br/>documento, nombre, contacto, estado"]
        CL2["Registrar · Cambiar contacto<br/>Suspender · Reactivar"]
        CL3[("esquema customers")]
        CL1 ~~~ CL2 ~~~ CL3
    end
    subgraph CU["Contexto Cuentas · subdominio principal"]
        direction TB
        CU1["<b>Titular</b>: id y nombre<br/><b>Cuenta</b>: saldo, motivos, salida del día<br/><b>Movimiento</b>"]
        CU2["Abrir · Depositar · Retirar · Transferir<br/>Congelar · Descongelar · Cerrar"]
        CU3[("esquema accounts")]
        CU1 ~~~ CU2 ~~~ CU3
    end
    subgraph TA["Contexto Tarjetas · subdominio de soporte"]
        direction TB
        TA1["<b>Nombre en la tarjeta</b>: solo texto<br/><b>Tarjeta</b>: huella, vencimiento, motivos"]
        TA2["Emitir · Bloquear<br/>Desbloquear · Cancelar"]
        TA3[("esquema cards")]
        TA1 ~~~ TA2 ~~~ TA3
    end
```

### Qué es un mapa de contextos

Un contexto acotado define dónde vale un modelo. El **mapa de contextos** (*context map*) muestra todos los
contextos y **cómo se relacionan**: quién depende de quién, qué se intercambian y quién traduce.

**Qué problema resuelve.** Sin él, cada parte da por hecho que las palabras significan lo mismo en todas. Se
comparten clases y tablas, y un cambio en una rompe otra sin que nadie lo esperara.

**Qué no es.** No es un diagrama de despliegue, de clases ni de flujo de datos. Tampoco describe un ideal: muestra
las relaciones que existen de verdad, y se actualiza cuando cambian.

**Cómo se lee:**

- **Upstream (proveedor):** sus cambios afectan al otro.
- **Downstream (consumidor):** recibe el efecto de esos cambios y decide cómo protegerse.
- La flecha indica influencia, no quién llama a quién.

**Cómo se construye:**

1. Se listan los contextos.
2. Por cada par, se pregunta si uno necesita algo del otro. Si no, no hay línea.
3. Se decide quién es upstream: aquel cuyo cambio obliga al otro a adaptarse.
4. Se anota qué cruza el límite: eventos, consultas o datos.
5. Se elige el patrón de la relación.

**Patrones de relación** (Eric Evans, *Domain-Driven Design Reference*):

| Patrón | Qué significa | En este banco |
|---|---|---|
| Asociación (*Partnership*) | Dos contextos se planifican juntos: si uno falla, fallan los dos | No |
| Núcleo compartido (*Shared Kernel*) | Comparten una parte pequeña del modelo, y cambiarla exige acuerdo | No: ningún concepto de negocio lo necesita |
| Cliente-proveedor (*Customer/Supplier*) | El upstream tiene en cuenta lo que necesita el downstream | **Sí**, en las dos relaciones |
| Conformista (*Conformist*) | El downstream acepta el modelo del upstream tal como es | No: Cuentas tiene su propio "titular" |
| Capa anticorrupción (*Anticorruption Layer*) | El downstream traduce lo que recibe a su propio modelo | **Sí**, en Cuentas y en Tarjetas |
| Servicio abierto (*Open Host Service*) | El upstream ofrece un acceso común para muchos consumidores | No: cada contexto tiene un solo consumidor |
| Lenguaje publicado (*Published Language*) | Un formato documentado para intercambiar información | **Sí**: eventos y `*Summary` |
| Caminos separados (*Separate Ways*) | No se integran, porque no compensa | Clientes y Tarjetas no tienen relación directa |
| Gran bola de lodo (*Big Ball of Mud*) | Una zona sin límites claros, que se aísla para que no contagie al resto | No |

**Ejemplo.** Clientes conoce documento, celular y correo. Cuentas solo necesita saber a nombre de quién está el dinero.
Clientes publica `CustomerSummary`, y la capa anticorrupción de Cuentas lo convierte en `AccountHolder` (id y nombre). Si
mañana Clientes separa los apellidos en dos campos, solo cambia esa traducción, no las reglas del dinero.

**Cuándo no hace falta.** Con un solo contexto no hay nada que relacionar.

### Mapa de contextos de este banco

```mermaid
flowchart LR
    CL["<b>Clientes</b><br/>soporte<br/><br/>Upstream<br/>Lenguaje publicado"]
    CU["<b>Cuentas</b><br/>principal<br/><br/>Downstream de Clientes: capa anticorrupción<br/>Upstream de Tarjetas: lenguaje publicado"]
    TA["<b>Tarjetas</b><br/>soporte<br/><br/>Downstream<br/>Capa anticorrupción"]
    CL -->|"Cliente-proveedor<br/>CustomerSuspended<br/>CustomerReactivated<br/>CustomerDirectory"| CU
    CU -->|"Cliente-proveedor<br/>AccountFrozen<br/>AccountUnfrozen<br/>AccountClosed<br/>AccountDirectory"| TA
```

La flecha va del proveedor (*upstream*) al consumidor (*downstream*). En el código, la dependencia va al
revés: Cuentas usa lo que publica Clientes, y Tarjetas, lo que publica Cuentas.

| Patrón | Dónde |
|---|---|
| Cliente-proveedor | En las dos relaciones |
| Lenguaje publicado | Eventos y consulta (`*Directory`) en el paquete raíz de cada contexto |
| Capa anticorrupción | En `infrastructure` del consumidor: `CustomerSummary` → `AccountHolder`; `AccountSummary` → cuenta apta para tarjeta |
| Núcleo compartido | No se usa: `Money` solo lo necesita Cuentas |

Tarjetas no conoce a Clientes.

## 6. Modelo táctico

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
            CardholderName name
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

### Agregados e invariantes

| Raíz | Invariantes |
|---|---|
| `Customer` | Documento válido según su tipo; documento y nombre no cambian; estado `ACTIVE` o `SUSPENDED` |
| `Account` | Saldo nunca negativo; operaciones en su moneda; congelada no saca dinero; cerrada no admite nada; salida del día ≤ límite |
| `Movement` | Inmutable; solo lo crea `Account` |
| `Card` | Cancelada es definitivo; activa solo sin motivos de bloqueo |

Reglas entre agregados, que garantizan la base de datos y los bloqueos: documento único y una
tarjeta vigente por cuenta.

### Decisiones

| Decisión | Motivo | Alternativa descartada |
|---|---|---|
| `Movement` es un agregado propio | El historial crece sin límite y ninguna regla lo lee | Colección dentro de `Account` |
| `Account` guarda `DailyOutflow` (día e importe) | La cuenta protege su límite sin leer el historial | Sumar los movimientos del día |
| El estado de cuenta y tarjeta se **deriva** | No puede existir una cuenta activa con motivos | Guardar estado y motivos por separado |
| Transferencia en una transacción | El dinero nunca queda en camino. Excepción consciente a "un agregado por transacción" | Saga, propia de microservicios |
| Eventos síncronos, en la misma transacción | Al responder "suspendido", ya no se puede retirar de ninguna cuenta. Si algo falla, se revierte todo, y no hay eventos perdidos ni desordenados. A cambio, un fallo en Tarjetas impide congelar la cuenta | Eventos posteriores al commit, que exigen outbox, reintentos e idempotencia: corresponden a la arquitectura de eventos |
| No hay agregado `Transfer` | Es un id común a dos movimientos, sin ciclo de vida | Agregado con estados |
| Dominio sin JPA, con entidades JPA aparte | Las reglas se leen sin ruido técnico. DDD no lo exige | Entidades anotadas |

Detalles que el código debe respetar:

- El tope de 12 dígitos enteros es del importe de una operación, no del saldo.
- La hora se obtiene de un `Clock` inyectado, **después** de bloquear la cuenta, truncada a microsegundos.
- Si el reloj da un día anterior al guardado en `DailyOutflow`, se mantiene el guardado.
- El vencimiento de la tarjeta se sigue calculando en UTC.
- Si falta el límite de una moneda o no es un importe válido, la aplicación no arranca.

### Estados

```mermaid
stateDiagram-v2
    state "Cliente activo" as CA
    state "Cliente suspendido" as CS
    [*] --> CA
    CA --> CS : suspender
    CS --> CA : reactivar
```

```mermaid
stateDiagram-v2
    [*] --> Activa
    Activa --> Congelada : primer motivo
    Congelada --> Congelada : añadir o quitar otro motivo
    Congelada --> Activa : se quita el último motivo
    Activa --> Cerrada : cerrar con saldo cero
    Cerrada --> [*]
```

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

## 7. Eventos y consultas entre contextos

| Evento | Publica | Reacciona | Efecto |
|---|---|---|---|
| `CustomerSuspended` | Clientes | Cuentas | Añade `HOLDER_SUSPENDED` a las cuentas no cerradas |
| `CustomerReactivated` | Clientes | Cuentas | Quita `HOLDER_SUSPENDED` |
| `AccountFrozen` | Cuentas, solo al pasar de activa a congelada | Tarjetas | Añade `ACCOUNT_FROZEN` a la tarjeta vigente |
| `AccountUnfrozen` | Cuentas, solo al quitar el último motivo | Tarjetas | Quita `ACCOUNT_FROZEN` |
| `AccountClosed` | Cuentas | Tarjetas | Cancela la tarjeta vigente |

- Son records con `UUID` e `Instant`, sin datos personales. No hay eventos sin consumidor.
- Se publican con `ApplicationEventPublisher` y se reciben con `@EventListener`: **misma
  transacción**. No se usan `@TransactionalEventListener` ni `@ApplicationModuleListener`.
- Los agregados registran sus eventos; el servicio de aplicación los publica al guardar.
- Cada `*Directory` ofrece una lectura simple y otra que bloquea la fila hasta el final de la transacción.

```mermaid
sequenceDiagram
    actor B as Banco
    participant CL as Clientes
    participant CU as Cuentas
    participant TA as Tarjetas
    B->>CL: Suspender cliente
    Note over CL,TA: Una sola transacción
    CL->>CL: Bloquea la fila y pasa a SUSPENDED
    CL->>CU: CustomerSuspended
    CU->>CU: Bloquea todas las cuentas y añade HOLDER_SUSPENDED
    CU->>TA: AccountFrozen, por cada cuenta que estaba activa
    TA->>TA: Añade ACCOUNT_FROZEN
    CL-->>B: 200 SUSPENDED
```

```mermaid
sequenceDiagram
    actor B as Banco
    participant CL as Clientes
    participant CU as Cuentas
    participant TA as Tarjetas
    B->>CL: Reactivar cliente
    CL->>CU: CustomerReactivated
    CU->>CU: Quita HOLDER_SUSPENDED
    alt no quedan motivos
        CU->>TA: AccountUnfrozen
        TA->>TA: Quita ACCOUNT_FROZEN
    else queda BANK_ORDER
        CU->>CU: Sigue congelada
    end
    CL-->>B: 200 ACTIVE
```

```mermaid
sequenceDiagram
    actor P as Persona
    participant CU as Cuentas
    participant TA as Tarjetas
    P->>CU: Cerrar cuenta
    CU->>CU: Exige activa y saldo cero
    CU->>TA: AccountClosed
    TA->>TA: Cancela la tarjeta vigente
    CU-->>P: 200 CLOSED
```

```mermaid
sequenceDiagram
    actor P as Persona
    participant TA as Tarjetas
    participant CU as Cuentas
    P->>TA: Emitir tarjeta
    TA->>CU: AccountDirectory, con bloqueo de la cuenta
    CU-->>TA: Nombre del titular y situación
    TA->>TA: Exige cuenta activa y ninguna tarjeta vigente
    TA->>TA: Genera el número y guarda huella y 4 últimos dígitos
    TA-->>P: 201, con el número completo por única vez
```

## 8. Concurrencia y fallos

### Reglas

1. En una operación de escritura, la **primera** lectura de un agregado existente ya lo bloquea.
2. Orden global de bloqueo: cliente → cuentas → tarjetas. Nunca al revés.
3. Varias cuentas se bloquean con un único método, `lockAll`, que ordena en la base
   (`ORDER BY id FOR UPDATE`). No se ordena con `UUID.compareTo`: Java y PostgreSQL ordenan los UUID
   de forma distinta, y mezclar ambos órdenes produce interbloqueos.
4. Suspender y reactivar bloquean todas las cuentas antes de publicar eventos.
5. Los motivos se guardan en la propia fila. En una tabla hija, una lectura que esperó un bloqueo
   puede devolver motivos antiguos.
6. Cualquier fallo revierte la transacción completa, incluidos los efectos en otros contextos.
7. `lock_timeout` de 5 s y pool de conexiones explícito de 10, configurables. Un bloqueo agotado o un
   interbloqueo se revierte y responde `503 TEMPORARILY_UNAVAILABLE`. Sin conexión libre, la operación no
   empieza y responde lo mismo.

### Carreras

| A la vez | Resultado |
|---|---|
| Dos retiros de una cuenta | El segundo espera y ve saldo y uso del día actualizados |
| Transferencias A→B y B→A | Mismo orden de bloqueo; terminan las dos |
| Abrir cuenta y suspender | Abrir toma `FOR SHARE` sobre el cliente, y suspender, `FOR UPDATE`. Si abre primero, la cuenta también se congela; si no, se rechaza |
| Emitir tarjeta y congelar o cerrar | Emitir toma `FOR UPDATE` sobre la cuenta. Si emite primero, la tarjeta se bloquea o cancela; si no, se rechaza |
| Dos emisiones para una cuenta | Se serializan; la segunda recibe `ACTIVE_CARD_EXISTS` |
| Cambiar contacto y suspender | El contacto bloquea al cliente, así que no borra la suspensión |
| Desbloquear tarjeta y congelar cuenta | Cada una toca su motivo; el orden no importa |

### Transferencia

```mermaid
sequenceDiagram
    actor P as Persona
    participant S as Servicio de aplicación
    participant D as FundsTransfer
    participant BD as PostgreSQL
    P->>S: Transferir de A a B
    S->>BD: lockAll(A, B)
    S->>D: Transferir importe
    D->>D: Comprueba reglas, carga A y abona B
    D-->>S: Dos movimientos con el mismo transferId
    S->>BD: Guarda cuentas y movimientos
    alt todo correcto
        BD-->>S: Commit
        S-->>P: 201
    else cualquier fallo
        BD-->>S: Rollback, nada cambia
        S-->>P: Error
    end
```

Orden de comprobación: formato, misma cuenta, existencia (origen y destino), estado del origen,
estado del destino, moneda, saldo y límite. Se devuelve el primer error.

## 9. Estructura del código

```text
com.example.bank
├── customers/     CustomerDirectory, CustomerSummary y eventos (lo único público)
│   ├── domain/          agregado, objetos de valor, repositorio (interfaz)
│   ├── application/     casos de uso y transacciones
│   ├── infrastructure/  JPA, consultas publicadas
│   └── web/             controladores y DTO
├── accounts/      AccountDirectory, AccountSummary y eventos
│   └── ...              infrastructure traduce Clientes y escucha sus eventos;
│                        web incluye GET /customers/{id}/accounts
├── cards/         no publica nada
│   └── ...              web incluye /accounts/{id}/cards
└── shared/        solo técnico: excepciones base, eventos de agregado, reloj, errores HTTP
```

```mermaid
flowchart TD
    W["web"] --> A["application"]
    W --> D
    A --> D["domain"]
    I["infrastructure"] --> D
    I --> A
```

- `web` usa del dominio los objetos de valor y los resultados, para convertirlos en peticiones y respuestas.
- `domain` usa solo Java y las clases base de `shared` sin dependencias técnicas.
- Los repositorios son interfaces de `domain`, sin tipos de Spring. Los implementa `infrastructure`.
- Los listados son consultas de lectura simples; aquí DDD roza CQRS, y se documenta.
- Se usan capas y no el vocabulario de puertos y adaptadores, que corresponde a hexagonal.

**Límites:** un módulo Maven con un paquete por contexto. Se descartaron un módulo Maven por contexto
(más configuración para solo tres) y los paquetes sin comprobación (nadie impide cruzarlos).

Tres tests los vigilan:

1. Spring Modulith `verify()`: Clientes → `shared`; Cuentas → Clientes y `shared`; Tarjetas → Cuentas y
   `shared`.
2. ArchUnit: `domain` no depende de Spring, JPA ni otras capas; `application` no depende de `web` ni
   de `infrastructure`.
3. Consulta al catálogo de PostgreSQL: ninguna clave foránea cruza esquemas.

### Stack

El mismo del proyecto actual (Java 21, Spring Boot 4.2.1, PostgreSQL 18, Flyway, springdoc y
Testcontainers), más Spring Modulith 2.2.0: `spring-modulith-api` y `spring-modulith-starter-test`, este solo
en tests. No se añaden sus starters de eventos.

## 10. Datos

Base nueva con los esquemas `customers`, `accounts` y `cards`, y una migración de Flyway por contexto en
una sola secuencia. Sin claves foráneas entre esquemas: solo se guarda el id. Se pierde la garantía de la base ante
un `INSERT` manual, y se gana que cada contexto pueda cambiar por separado.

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

- `customer`: documento único por tipo y número, y `CHECK` en `status`.
- `account`: `CHECK (balance >= 0)` y
  `CHECK (closed_at IS NULL OR (balance = 0 AND cardinality(freeze_reasons) = 0))`.
- `card`: índice único parcial sobre `account_id` `WHERE cancelled_at IS NULL`.
- Las demás restricciones e índices actuales se conservan.

### Ejecución local

Los dos proyectos usan el **mismo servidor** PostgreSQL y **bases distintas**. Las próximas arquitecturas harán lo
mismo: así cada una puede llamar a sus esquemas como sus contextos sin chocar con las demás.

| | `layered-architecture` | `domain-driven-design` |
|---|---|---|
| API | 8080 | 8081 (`SERVER_PORT`) |
| Servidor PostgreSQL | `DB_PORT`, 5432 por defecto | El mismo `DB_PORT`, 5432 por defecto |
| Base de datos | `bank` | `bank_ddd` |

- La base se crea una vez: `docker exec <contenedor> createdb -U bank bank_ddd`. Flyway crea los esquemas y las tablas.
- En este equipo el servidor es `bank-account-api-postgres-1`, en el puerto 55432 (`export DB_PORT=55432`).
- El proyecto tiene su propio `compose.yaml` (`bank-ddd`), que ya crea `bank_ddd`, para quien no tenga un servidor en marcha.
- Los tests no usan este servidor: Testcontainers crea uno temporal.
- Borrar el volumen del servidor borra los datos de todos los proyectos. El README lo advierte.
- Antes de arrancar se comprueba que 8081 está libre: `lsof -nP -iTCP:8081 -sTCP:LISTEN`.

## 11. API

Se mantiene `/api/v1` y todas las rutas actuales: el modelo no da motivos para cambiarlas.

| Endpoint | Cambio |
|---|---|
| `POST /customers`, `GET /customers/{id}`, `PUT /customers/{id}/contact` | La respuesta añade `status` |
| `GET /customers/{id}/accounts` | Misma ruta, servida por Cuentas |
| `POST /accounts`, `GET /accounts/{id}` | La respuesta añade `status` y `freezeReasons` |
| `POST /accounts/{id}/deposits`, `/withdrawals`, `POST /transfers` | Errores nuevos |
| `GET /accounts/{id}/movements` | Igual |
| `/accounts/{id}/cards`, `/cards/{id}` y sus acciones | La respuesta añade `blockReasons` |

Endpoints nuevos, sin cuerpo; responden `200` con el recurso:

| Endpoint | Errores, además de `400` por id mal formado |
|---|---|
| `POST /customers/{id}/suspend` y `/reactivate` | `CUSTOMER_NOT_FOUND` |
| `POST /accounts/{id}/freeze` y `/unfreeze` (motivo `BANK_ORDER`) | `ACCOUNT_NOT_FOUND`, `ACCOUNT_CLOSED` |
| `POST /accounts/{id}/close` | `ACCOUNT_NOT_FOUND`, `ACCOUNT_FROZEN`, `ACCOUNT_NOT_EMPTY` |

Si queda otro motivo, `unfreeze` y `unblock` responden `200` con el estado real y los motivos restantes.

| Código nuevo | HTTP | Cuándo |
|---|---|---|
| `CUSTOMER_SUSPENDED` | 422 | Abrir una cuenta a un cliente suspendido |
| `ACCOUNT_FROZEN` | 422 | Retirar, enviar una transferencia, emitir tarjeta o cerrar |
| `ACCOUNT_CLOSED` | 422 | Operar con una cuenta cerrada, salvo consultarla o volver a cerrarla |
| `ACCOUNT_NOT_EMPTY` | 422 | Cerrar con saldo |
| `DAILY_LIMIT_EXCEEDED` | 422 | Superar el límite del día |
| `TEMPORARILY_UNAVAILABLE` | 503 | Bloqueo agotado, interbloqueo o sin conexión libre con la base; se puede reintentar |

**Postman:** colección y entorno propios en `domain-driven-design/postman`, generados desde OpenAPI como
ahora, con "DDD" en el nombre. Los scripts solo reutilizan cuentas activas.

## 12. Documentación

En `domain-driven-design/docs`, con `README.md` como índice y orden de lectura:

| Documento | Contenido | Diagramas |
|---|---|---|
| `01-conceptos.md` | Una ficha por patrón | Relación entre patrones |
| `02-negocio.md` | Reglas y casos de uso | Flujos |
| `03-lenguaje-ubicuo.md` | Glosario por contexto | – |
| `04-contextos.md` | Subdominios, contextos y mapa | Mapa de contextos |
| `05-modelo-tactico.md` | Agregados, invariantes y el test que fija cada una | Clases y estados |
| `06-arquitectura.md` | Capas, datos, API, concurrencia y comparación con `layered-architecture` | Capas, tablas y secuencias |
| `decisiones/NNN-*.md` | Una por decisión: contexto, alternativas, decisión y consecuencias | – |

Cada ficha dice: qué problema resuelve, teoría breve, cómo se representa, dónde está en el código, qué pasaría sin
él y cuándo no usarlo. Los patrones que no se aplican (CQRS, event sourcing, saga, outbox, núcleo
compartido) figuran con su motivo.

Los diagramas de este diseño se trasladan a esos documentos, actualizados con el código final.

## 13. Tests

| Tipo | Qué comprueba |
|---|---|
| Dominio | Reglas, invariantes y todas las transiciones, sin Spring ni Docker |
| Persistencia | Ida y vuelta de cada agregado completo; restricciones de la base |
| Concurrencia | Cada fila de "Carreras", y suspender durante transferencias con ids que Java y PostgreSQL ordenan distinto |
| Fallos | Error provocado al abonar y al bloquear la tarjeta: nada cambia |
| Tiempo | Cambio de día en Lima, también de mes y de año, con reloj fijo |
| Web y API | Contratos, errores y datos enmascarados |
| Arquitectura | Los tres tests de la sección 9 |
| Documentación | Cada identificador del glosario existe en su contexto; rutas y enlaces existen; los códigos de error coinciden con OpenAPI |
| Postman | Colección al día con OpenAPI y ejecutable |

Los bloques Mermaid se comprueban con `mermaid-cli` antes de entregar, fuera de `verify` para no exigir Node.js.
`LegacyAccountIT` y los casos de claves foráneas entre contextos no se trasladan.

## 14. Límites conocidos

- **Sin autenticación:** quien conozca un `id` puede suspender, congelar o cerrar. El README lo advierte.
- `freezeReasons` revela a quien conozca el id de la cuenta que su titular está suspendido.
- Repetir un `POST` de dinero tras un corte de red puede duplicarlo. Falta una clave de idempotencia.
- No hay reverso de operaciones confirmadas.
- No se guarda quién congeló o bloqueó, ni cuándo.
- Un fallo en Tarjetas impide congelar o cerrar la cuenta: es el precio de la transacción única.

## Acceptance criteria (po)

Los nombres se ajustaron a los de este diseño.

### Clientes

1. Se conservan alta, consulta, contacto y lista de cuentas, con su normalización, validación, enmascarado y
   `Cache-Control: no-store`.
2. Diez altas simultáneas del mismo documento crean un cliente y dan nueve `CUSTOMER_ALREADY_EXISTS`.
3. Un cliente nace `ACTIVE` y su respuesta muestra `status`.
4. Un cliente suspendido puede consultarse, cambiar su contacto y listar sus cuentas.

### Cuentas

5. Se conservan apertura, consulta, depósito, retiro y movimientos. La respuesta no incluye `customerId`.
6. Abrir una cuenta a un cliente suspendido da `CUSTOMER_SUSPENDED` y no la crea.
7. Una cuenta congelada acepta depósitos y transferencias recibidas. Retirar, enviar y emitir tarjeta dan
   `ACCOUNT_FROZEN`.
8. En una cuenta cerrada, depositar, retirar, transferir (origen o destino), congelar, descongelar y emitir dan
   `ACCOUNT_CLOSED`. Se puede seguir consultando.
9. Cerrar una cuenta activa con saldo 0.00 la deja `CLOSED` y cancela su tarjeta vigente.
10. Cerrar con 0.01 da `ACCOUNT_NOT_EMPTY`; cerrar una congelada da `ACCOUNT_FROZEN`. Nada cambia.
11. Congelar añade `BANK_ORDER` y descongelar lo quita. Vuelve a `ACTIVE` solo sin motivos.
12. Repetir congelar, descongelar o cerrar responde `200` sin cambios.

### Límite diario

13. Sin salidas hoy, retirar 5000.00 PEN se acepta y 0.01 más da `DAILY_LIMIT_EXCEEDED`. Igual con 1500.00 USD.
14. Retiros y transferencias enviadas suman juntos.
15. No suman depósitos, transferencias recibidas ni operaciones rechazadas.
16. Con el límite agotado, a las `04:59:59.999Z` se rechaza y a las `05:00:00Z` se acepta.
17. El límite se cambia por configuración. Con un valor 0, negativo o no válido, la aplicación no arranca.
18. Agotar el límite de una cuenta no afecta a otra del mismo cliente.

### Transferencias

19. Los errores siguen el orden de la sección 8.
20. Genera `TRANSFER_OUT` y `TRANSFER_IN` con el mismo `transferId`. Si algo falla, no cambia ningún saldo,
    movimiento ni uso del día.
21. Las transferencias cruzadas simultáneas terminan y conservan el dinero total.

### Tarjetas

22. Se conservan emisión, lista, consulta, bloqueo, desbloqueo y cancelación. La respuesta añade `blockReasons`.
23. Al congelar la cuenta, su tarjeta vigente ya aparece `BLOCKED` en la primera consulta posterior.
24. Al volver la cuenta a `ACTIVE`, se quita `ACCOUNT_FROZEN`. Con `CARDHOLDER_REQUEST`, sigue `BLOCKED`.
25. Desbloquear quita solo `CARDHOLDER_REQUEST`.
26. Un bloqueo pedido con la cuenta congelada sobrevive al descongelamiento.
27. Cancelar es definitivo. Bloquear o desbloquear una cancelada da `CARD_CANCELLED`.
28. Diez emisiones simultáneas para una cuenta crean una sola tarjeta.

### Suspensión y reactivación

29. Suspender congela todas las cuentas no cerradas y bloquea sus tarjetas. Funciona también sin cuentas.
30. Reactivar quita solo `HOLDER_SUSPENDED`. Se prueban: cuenta congelada por el banco antes y durante la
    suspensión, solo suspensión, tarjeta bloqueada por el titular y tarjeta cancelada durante la suspensión.
31. Repetir suspender o reactivar responde `200` sin cambios.
32. Si falla una cuenta o una tarjeta, no cambia nada.

### Invariantes

- I1. El saldo nunca es negativo y es igual a entradas menos salidas.
- I2. Las salidas de una cuenta en un día de Lima no superan el límite vigente en cada operación.
- I3. Una cuenta congelada o cerrada no registra salidas; una cerrada tiene saldo 0 y ningún movimiento posterior.
- I4. No hay tarjetas `ACTIVE` en cuentas congeladas o cerradas.
- I5. Un cliente suspendido no tiene cuentas `ACTIVE`.
- I6. Una cuenta tiene como máximo una tarjeta vigente.
- I7. Ninguna respuesta ni log contiene documento, celular, correo ni número de tarjeta completos, salvo el número
  en la respuesta de emisión.

### Contextos, documentación y repositorio

33. Cada clase de negocio pertenece a un solo contexto.
34. Un test de `verify` falla ante una dependencia que el mapa no permite.
35. Entre contextos se referencia por id, y ninguno modifica tablas de otro.
36. Las reglas de negocio se prueban sin Spring, Docker ni base de datos.
37. `docs` cubre lo indicado en la sección 12, con índice.
38. Existen los diagramas de esa sección y todos se dibujan sin error.
39. Cada invariante enlaza al test que la fija, y ese test pasa.
40. El usuario puede responder solo con los documentos: por qué la transferencia no está en una entidad, qué es una raíz
    de agregado, quién impone el límite diario y cómo se entera Tarjetas de un congelamiento.
41. `layered-architecture` conserva el historial (`git log --follow`) y su `verify` termina en verde.
42. El `verify` de `domain-driven-design` termina en verde desde una copia aislada de la carpeta.
43. Los dos proyectos se ejecutan a la vez contra el mismo servidor, cada uno con su base, sin ver los datos del otro.
44. La colección de Postman cubre todos los endpoints y termina sin fallos dos veces seguidas. Incluye cuenta congelada,
    límite excedido y cierre.
45. El README raíz enlaza cada arquitectura disponible, su documentación y su colección.

## Architecture notes (architect)

- Comprobado con PostgreSQL 18 en un proyecto temporal: los dos órdenes de abrir y suspender; el interbloqueo al
  mezclar el orden de Java con el de la base; los motivos antiguos al usar una tabla hija; y un `Set` de enum como
  `varchar[]` con la validación de esquema de Hibernate.
- Comprobado con Spring Boot 4.2.1: Spring Modulith 2.2.0 pasa con un modelo correcto y falla si Cuentas usa una clase
  interna de Clientes.
- Supuesto, pendiente de los tests del proyecto: las demás carreras de la sección 8.
- El bloqueo a través de la consulta publicada es el acoplamiento más fuerte. Funciona porque hay una sola base;
  en microservicios habría que sustituirlo.
- Suspender cuesta en proporción al número de cuentas del cliente, que no tiene tope.
- Qué haría cambiar la transferencia en una transacción: enviar a otros bancos o repartir las cuentas en varias bases.

## Anexo: teoría de DDD

DDD es una forma de desarrollar software en la que el modelo del negocio guía el código. Tiene dos partes:

- **Diseño estratégico:** dividir el problema y poner límites. Se hace primero.
- **Diseño táctico:** construir el modelo dentro de cada límite.

```mermaid
flowchart TD
    D["Dominio: el problema"] --> S["Subdominios: partes del problema"]
    S --> C["Contextos acotados: límites de la solución"]
    L["Lenguaje ubicuo"] --- C
    C --> M["Mapa de contextos: relaciones"]
    C --> A["Agregados"]
    A --> E["Entidades"]
    A --> V["Objetos de valor"]
    A --> EV["Eventos de dominio"]
    A --- R["Repositorios"]
    SD["Servicios de dominio"] --> A
```

### Estratégico

| Concepto | Qué es | Qué pasa sin él | Sección |
|---|---|---|---|
| Subdominio | Una parte del problema. Puede ser principal (lo que distingue al negocio), de soporte (necesario, pero no distintivo) o genérico (se compra o reutiliza) | Se dedica el mismo esfuerzo a todo | 5 |
| Contexto acotado | El límite dentro del cual un modelo y sus palabras tienen un solo significado | Una clase `Cliente` gigante que intenta servir a todos | 5 |
| Lenguaje ubicuo | Las mismas palabras en las conversaciones, los documentos y el código | Hay que traducir entre negocio y código, y ahí nacen los errores | 4 |
| Mapa de contextos | Las relaciones entre contextos | Dependencias ocultas | 5 |

Subdominio y contexto no son lo mismo: el primero pertenece al **problema** y el segundo, a la **solución**. Aquí
coinciden uno a uno, pero no siempre es así.

### Táctico

| Concepto | Qué es | Qué pasa sin él | Ejemplo |
|---|---|---|---|
| Entidad | Tiene identidad: sigue siendo la misma aunque cambien sus datos | Se confunden dos cuentas con el mismo saldo | `Account` |
| Objeto de valor | Se define por su valor, es inmutable y siempre válido | Importes sueltos, sin moneda y validados en muchos sitios | `Money` |
| Agregado | Grupo de objetos que se modifica como una unidad y mantiene sus reglas | Cualquiera puede dejar un saldo en negativo | `Account` |
| Raíz de agregado | La única entrada al agregado desde fuera | Se cambian sus partes sin pasar por las reglas | `Account.withdraw()` |
| Invariante | Regla que se cumple siempre al terminar una operación | Datos incoherentes | Salida del día ≤ límite |
| Evento de dominio | Un hecho del negocio que ya ocurrió; se nombra en pasado | Un contexto llama directamente a otro | `AccountFrozen` |
| Repositorio | Guarda y recupera agregados completos, sin mostrar cómo | SQL mezclado con las reglas | `AccountRepository` |
| Servicio de dominio | Una regla que no pertenece a una sola entidad | Se fuerza dentro de una de ellas | `FundsTransfer` |
| Servicio de aplicación | Coordina un caso de uso y su transacción, sin reglas de negocio | Reglas repartidas por los controladores | Suspender un cliente |

**Reglas para diseñar agregados** (Vaughn Vernon, *Implementing Domain-Driven Design*):

1. Proteger dentro del agregado las invariantes que deben cumplirse siempre.
2. Hacerlos pequeños. Por eso los movimientos no están dentro de la cuenta.
3. Referirse a otros agregados solo por su id.
4. Usar consistencia eventual fuera del límite. Este diseño **no la sigue** en la transferencia ni en la suspensión, y
   la tabla de decisiones de la sección 6 explica por qué.

### Cuándo no usar DDD

En aplicaciones que solo registran y consultan datos, con pocas reglas, añade clases y capas sin beneficio. Compensa cuando
las reglas son complejas, cambian a menudo y distintas áreas usan las mismas palabras con significados diferentes.
