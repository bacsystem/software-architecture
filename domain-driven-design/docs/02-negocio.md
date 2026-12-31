# El negocio

Un banco pequeño: registra clientes, les abre cuentas en soles o dólares, mueve su dinero y emite tarjetas de débito.

## Reglas

### Clientes

- No hay dos clientes con el mismo tipo y número de documento.
- El documento y el nombre no cambian. El celular y el correo, sí.
- **Suspender** a un cliente congela sus cuentas no cerradas e impide abrirle otras. Se le puede seguir consultando y cambiar su
  contacto.
- **Reactivarlo** retira solo el motivo "titular suspendido". Si el banco congeló además una cuenta, sigue congelada.

### Cuentas

- El saldo nunca es negativo.
- **Activa:** opera con normalidad.
- **Congelada:** recibe dinero, pero no lo deja salir. Tampoco permite emitir tarjetas ni cerrarla.
- **Cerrada:** es definitivo y no admite ninguna operación, tampoco recibir dinero. Solo se cierra una cuenta activa y con saldo 0.00.
- Los motivos para congelar son dos, y pueden coexistir: `HOLDER_SUSPENDED` (titular suspendido) y `BANK_ORDER` (decisión del banco).
  La cuenta vuelve a estar activa cuando no queda ninguno.

### Límite diario

- De cada cuenta pueden salir 5000.00 soles o 1500.00 dólares al día, entre retiros y transferencias enviadas. Llegar justo al límite
  se acepta.
- El día va de 00:00 a 24:00 en Lima.
- Transferir entre cuentas propias también cuenta. Una operación rechazada, no.
- Es configurable. Si cambia, lo que ya salió hoy se compara con el valor nuevo.

### Tarjetas

- Cada cuenta tiene como máximo una tarjeta vigente, activa o bloqueada.
- Se bloquea por dos motivos, que pueden coexistir: `CARDHOLDER_REQUEST` (lo pidió el titular) y `ACCOUNT_FROZEN` (su cuenta está congelada).
- Desbloquear retira solo la petición del titular.
- **Cancelar** es definitivo y permite emitir otra. Cerrar la cuenta cancela su tarjeta.
- Vence a fin de mes, cinco años después de emitirse. Esta fecha se calcula en UTC.
- El número completo solo se muestra al emitirla, y no se guarda.

### Repetir una acción

Suspender, reactivar, congelar, descongelar, cerrar, bloquear, desbloquear y cancelar se pueden repetir: responden `200` y no cambian
nada.

## Casos de uso

| Contexto | Caso de uso | Clase |
|---|---|---|
| Clientes | Registrar, consultar, cambiar contacto, suspender, reactivar | [`CustomerService`](../src/main/java/com/example/bank/customers/application/CustomerService.java) |
| Cuentas | Abrir, consultar, listar, ver movimientos, congelar, descongelar, cerrar | [`AccountService`](../src/main/java/com/example/bank/accounts/application/AccountService.java) |
| Cuentas | Depositar, retirar, transferir | [`MoneyService`](../src/main/java/com/example/bank/accounts/application/MoneyService.java) |
| Tarjetas | Emitir, consultar, listar, bloquear, desbloquear, cancelar | [`CardService`](../src/main/java/com/example/bank/cards/application/CardService.java) |

## Flujos

### Retirar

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

### Transferir

Se devuelve el primer error, en este orden: formato, misma cuenta, existencia, estado del origen, estado del destino, moneda, saldo y
límite. Lo prueba [`MoneyServiceIT#checksTransferRulesInOrder`](../src/test/java/com/example/bank/accounts/application/MoneyServiceIT.java).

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

### Suspender a un cliente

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

### Reactivar a un cliente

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

### Cerrar una cuenta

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

### Emitir una tarjeta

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

Si el número generado ya existe, se genera otro: [`CardServiceTest#generatesAnotherNumberWhenTheFingerprintAlreadyExists`](../src/test/java/com/example/bank/cards/application/CardServiceTest.java).

## Fuera de este proyecto

Autenticación, pago con tarjeta, intereses, comisiones, cambio de moneda y reverso de operaciones.
