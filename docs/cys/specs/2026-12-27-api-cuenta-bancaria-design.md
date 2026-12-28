# API de cuenta bancaria: diseño

- Fecha: 2026-12-27
- Rama de integración: `feature/api-cuenta-bancaria` (base: `develop`)

## 1. Objetivo

API REST de demostración para un cliente. Permite abrir cuentas, depositar,
retirar, transferir entre cuentas de la misma moneda y consultar el historial
de movimientos.

Se considera lograda cuando:

- El saldo nunca queda negativo, tampoco con operaciones simultáneas.
- Cada cambio de saldo tiene su movimiento, y ambos cuadran siempre.
- Se levanta en local siguiendo el README y se puede enseñar con Swagger UI.
- `./mvnw verify` termina en verde.

### Fuera de alcance

Cierre de cuentas, gestión de clientes, autenticación, comisiones, conversión
de moneda, despliegue e idempotencia (ver sección 8).

## 2. Stack

| Pieza | Elección |
|---|---|
| Lenguaje | Java 21 |
| Framework | Spring Boot 4.2.1 (Web MVC, Validation, Data JPA) |
| Build | Maven, con wrapper (`./mvnw`) |
| Base de datos | PostgreSQL 18 |
| Migraciones | Flyway |
| Documentación | springdoc-openapi 3.3.1 (Swagger UI) |
| Tests | JUnit 5+, MockMvc, Testcontainers |

Las versiones que gestiona Spring Boot no se fijan a mano. El `pom.xml` compila
con `release` 21 aunque la máquina use un JDK posterior.

## 3. Arquitectura

Un solo servicio, paquete raíz `com.example.bankaccount`:

| Paquete | Responsabilidad | Puede depender de |
|---|---|---|
| `web` | Controladores, DTO, traducción de errores a HTTP | `application`, `domain` |
| `application` | Casos de uso y límites de transacción | `domain` |
| `domain` | Entidades JPA, reglas de dinero y cuenta, repositorios, excepciones de negocio | ninguno de los anteriores |

Las entidades no salen por la API: `web` siempre responde con DTO. Las entidades
llevan anotaciones JPA directamente; no hay un modelo de persistencia aparte.

## 4. Modelo de datos

Una migración de Flyway crea ambas tablas. Hibernate solo valida el esquema
(`ddl-auto=validate`).

### `account`

| Columna | Tipo | Reglas |
|---|---|---|
| `id` | `UUID` | Clave primaria |
| `account_number` | `VARCHAR(14)` | Único, no nulo |
| `holder_name` | `VARCHAR(120)` | No nulo |
| `currency` | `VARCHAR(3)` | No nulo, `CHECK` en `PEN`, `USD` |
| `balance` | `NUMERIC(19,2)` | No nulo, `CHECK (balance >= 0)` |
| `created_at` | `TIMESTAMPTZ` | No nulo |

`account_number` son 14 dígitos: el valor de una secuencia de PostgreSQL,
completado con ceros a la izquierda.

### `movement`

Solo inserción: la aplicación nunca actualiza ni borra filas.

| Columna | Tipo | Reglas |
|---|---|---|
| `id` | `BIGINT` identity | Clave primaria; da el orden de los movimientos |
| `account_id` | `UUID` | No nulo, clave foránea a `account` |
| `type` | `VARCHAR(20)` | No nulo, `CHECK` en `DEPOSIT`, `WITHDRAWAL`, `TRANSFER_IN`, `TRANSFER_OUT` |
| `amount` | `NUMERIC(19,2)` | No nulo, `CHECK (amount > 0)` |
| `balance_after` | `NUMERIC(19,2)` | No nulo, `CHECK (balance_after >= 0)` |
| `transfer_id` | `UUID` | Obligatorio en `TRANSFER_*`, nulo en el resto (`CHECK`) |
| `created_at` | `TIMESTAMPTZ` | No nulo |

Índice en `(account_id, id DESC)` para el historial.

## 5. Reglas de negocio

- **Importes:** `BigDecimal`, mayores que 0, con 2 decimales y 12 dígitos
  enteros como máximo. Si no cumplen, se rechazan; nunca se redondean.
- **Apertura:** toda cuenta empieza con saldo 0 y sin movimientos.
- **Titular:** se eliminan los espacios de los extremos; de 1 a 120 caracteres.
- **Atomicidad:** el saldo y sus movimientos se escriben en la misma
  transacción. Si algo falla, no cambia nada.
- **Concurrencia:** cada operación de dinero lee la cuenta con bloqueo de fila
  (`PESSIMISTIC_WRITE`) antes de comprobar el saldo.
- **Transferencias:** las dos cuentas se bloquean por orden ascendente de `id`,
  sin importar cuál es el origen, para evitar interbloqueos. Generan un
  `TRANSFER_OUT` y un `TRANSFER_IN` con el mismo `transfer_id`.
- **Orden de comprobación en transferencias:** misma cuenta, existencia, moneda
  y saldo. Se devuelve el primer error encontrado.

## 6. API

Prefijo `/api/v1`, JSON. Los importes viajan como texto con 2 decimales en las
respuestas (`"150.00"`). En las peticiones también son texto y se acepta
`"150"`, `"150.5"` o `"150.50"`; un número JSON o la notación exponencial se
rechazan. Las fechas usan ISO-8601 en UTC.

| Método y ruta | Entrada | Éxito |
|---|---|---|
| `POST /accounts` | `holderName`, `currency` | `201`, `Location`, cuenta |
| `GET /accounts/{id}` | | `200`, cuenta |
| `POST /accounts/{id}/deposits` | `amount` | `201`, movimiento |
| `POST /accounts/{id}/withdrawals` | `amount` | `201`, movimiento |
| `POST /transfers` | `sourceAccountId`, `targetAccountId`, `amount` | `201`, transferencia |
| `GET /accounts/{id}/movements` | `page` (0), `size` (20, de 1 a 100) | `200`, página |

Los `201` de depósitos, retiros y transferencias no llevan `Location`, porque no
existe una ruta para consultarlos de forma individual.

### Respuestas

Cuenta:

```json
{
  "id": "7b0c3c52-6a54-4a43-9f0e-0d6f0f3a1c11",
  "accountNumber": "00000000000001",
  "holderName": "Ana Pérez",
  "currency": "PEN",
  "balance": "150.00",
  "createdAt": "2026-12-27T15:04:05Z"
}
```

Movimiento (`transferId` es `null` en depósitos y retiros):

```json
{
  "id": 1,
  "accountId": "7b0c3c52-6a54-4a43-9f0e-0d6f0f3a1c11",
  "type": "DEPOSIT",
  "amount": "150.00",
  "balanceAfter": "150.00",
  "transferId": null,
  "createdAt": "2026-12-27T15:04:05Z"
}
```

Transferencia:

```json
{
  "transferId": "c1a4f7de-2f0b-4a53-8a55-5f1f6f0f7a22",
  "sourceAccountId": "7b0c3c52-6a54-4a43-9f0e-0d6f0f3a1c11",
  "targetAccountId": "e52f3a0c-4f55-4c0c-9b8e-3a7d6e1b9c33",
  "amount": "50.00",
  "currency": "PEN",
  "createdAt": "2026-12-27T15:10:00Z"
}
```

Página de movimientos, del más reciente al más antiguo (`id` descendente):

```json
{
  "items": [],
  "page": 0,
  "size": 20,
  "totalItems": 0,
  "totalPages": 0
}
```

### Errores

Formato `application/problem+json` (RFC 9457) con un campo adicional `code`.
Los errores de validación de campos añaden `errors`, una lista de
`{ "field", "message" }`.

| Estado | `code` | Cuándo |
|---|---|---|
| `400` | `VALIDATION_ERROR` | Campo ausente o no válido, moneda no admitida, UUID o paginación no válidos, JSON mal formado |
| `404` | `ACCOUNT_NOT_FOUND` | La cuenta no existe, también en historial y transferencias |
| `422` | `INSUFFICIENT_FUNDS` | El saldo no alcanza |
| `422` | `CURRENCY_MISMATCH` | Las cuentas tienen monedas distintas |
| `422` | `SAME_ACCOUNT_TRANSFER` | Origen y destino son la misma cuenta |
| `500` | `INTERNAL_ERROR` | Fallo inesperado; se registra en el log y no expone detalles |

Los errores propios de HTTP (ruta inexistente, método o tipo de contenido no
admitido) conservan el estado estándar de Spring, sin `code`.

## 7. Tests y ejecución

| Nivel | Cubre | Herramientas |
|---|---|---|
| Unitarios | Reglas de importes, saldo y moneda | JUnit, sin Spring |
| Web | Validación, formato JSON, estado y `code` de cada error | MockMvc |
| Integración | Flujos completos, migraciones y restricciones | Testcontainers con PostgreSQL 18 |

Casos obligatorios de integración:

1. **Retiros simultáneos:** con saldo 100, diez retiros de 20 a la vez dan cinco
   aceptados, cinco `INSUFFICIENT_FUNDS` y saldo 0.
2. **Transferencias cruzadas:** A→B y B→A en paralelo y repetidas terminan sin
   interbloqueo y conservan el dinero total.
3. **Todo o nada:** si falla el abono de una transferencia, no cambia ningún
   saldo ni queda ningún movimiento.
4. **Cuadre:** el saldo es igual a las entradas menos las salidas de la cuenta.

No se usa H2: su bloqueo de filas difiere del de PostgreSQL.

`./mvnw verify` ejecuta todos los niveles y requiere Docker en marcha. Al
escribir esta spec, Docker Desktop está instalado en la máquina de desarrollo,
pero apagado: hay que abrirlo antes de ejecutar el plan.

En local, `docker compose up -d` levanta PostgreSQL y `./mvnw spring-boot:run`
arranca la API en el puerto 8080, con Swagger UI en `/swagger-ui.html`. El README
documenta los requisitos, el arranque, los tests y un recorrido con `curl`.

## 8. Límite conocido

Si un cliente reintenta un `POST` tras un corte de red, la operación puede
duplicarse. La mejora prevista es una cabecera `Idempotency-Key`; queda fuera de
esta demo y se menciona en el README.
