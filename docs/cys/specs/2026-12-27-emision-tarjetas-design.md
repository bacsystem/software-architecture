# Emisión de tarjetas: diseño

- Fecha: 2026-12-27
- Rama de integración: `feature/emision-tarjetas` (base: `develop`)
- Amplía: `docs/cys/specs/2026-12-27-api-cuenta-bancaria-design.md`

## 1. Objetivo

Emitir una tarjeta de débito ligada a una cuenta y gestionar su ciclo de vida:
consultarla, bloquearla, desbloquearla y cancelarla.

Se considera lograda cuando:

- Una cuenta nunca tiene más de una tarjeta vigente, tampoco con emisiones
  simultáneas.
- El número completo solo aparece en la respuesta de emisión: no se guarda, no
  se registra en logs y no se puede volver a consultar.
- Los tests existentes siguen pasando y `./mvnw verify` termina en verde.

### Fuera de alcance

Compras, CVV, PIN, límites, tarjetas físicas, renovación automática, tarjetas
adicionales y autenticación.

## 2. Arquitectura

Se mantienen el stack, las capas y las convenciones actuales:

- `domain`: entidad `Card`, su estado, el número de tarjeta y el repositorio.
- `application`: `CardService`, con los casos de uso, las transacciones y el
  cálculo de la huella.
- `web`: `CardController`, sus DTO y la traducción de los errores nuevos.

La migración `V2` crea la tabla. `V1` no se modifica.

## 3. Modelo de datos

### `card`

| Columna | Tipo | Reglas |
|---|---|---|
| `id` | `UUID` | Clave primaria |
| `account_id` | `UUID` | No nulo, clave foránea a `account` |
| `holder_name` | `VARCHAR(120)` | No nulo; copia del titular al emitir |
| `last_four` | `VARCHAR(4)` | No nulo, `CHECK` de 4 dígitos |
| `number_fingerprint` | `VARCHAR(64)` | No nulo, único |
| `expires_on` | `DATE` | No nulo |
| `status` | `VARCHAR(10)` | No nulo, `CHECK` en `ACTIVE`, `BLOCKED`, `CANCELLED` |
| `created_at` | `TIMESTAMPTZ` | No nulo |

Índices:

- Único parcial en `account_id` donde `status <> 'CANCELLED'`: garantiza una
  sola tarjeta vigente por cuenta.
- `(account_id, created_at DESC)` para la lista.

## 4. Reglas de negocio

### Número de tarjeta

- 16 dígitos: prefijo `999999`, 9 dígitos de `SecureRandom` y dígito de control
  Luhn. El prefijo no pertenece a Visa ni a Mastercard.
- La huella es el HMAC-SHA256 del número, en hexadecimal minúscula. Si ya
  existe, se genera otro número.
- La clave se lee de `CARD_FINGERPRINT_KEY` en UTF-8. Tiene un valor de ejemplo
  para la demo; si está vacía, la aplicación no arranca. Al cambiarla, las
  huellas anteriores dejan de detectar duplicados.
- El tipo que contiene el número lo enmascara en su `toString()`, para que no
  acabe en un log por accidente.

### Emisión

- Orden de comprobación: la cuenta existe y no tiene una tarjeta vigente.
- La fila de la cuenta se bloquea durante la emisión. El índice único parcial
  es la segunda barrera.
- La tarjeta nace `ACTIVE`. No se exige saldo.
- Vence el último día del mes, 5 años después de la fecha de emisión en UTC.

### Estados

`ACTIVE` y `BLOCKED` son vigentes; `CANCELLED` es definitivo.

| Acción | `ACTIVE` | `BLOCKED` | `CANCELLED` |
|---|---|---|---|
| Bloquear | pasa a `BLOCKED` | sin cambios | error `CARD_CANCELLED` |
| Desbloquear | sin cambios | pasa a `ACTIVE` | error `CARD_CANCELLED` |
| Cancelar | pasa a `CANCELLED` | pasa a `CANCELLED` | sin cambios |

- «Sin cambios» responde `200` con la tarjeta tal como está.
- Cada acción bloquea la fila de la tarjeta antes de leer su estado.
- Una tarjeta vencida no cambia de estado sola y sigue contando como vigente.
  Para reemplazarla se cancela y se emite otra.

## 5. API

Prefijo `/api/v1`. Ningún endpoint nuevo lleva cuerpo de entrada.

| Método y ruta | Éxito |
|---|---|
| `POST /accounts/{id}/cards` | `201`, `Location: /api/v1/cards/{cardId}`, `Cache-Control: no-store`, tarjeta con número completo |
| `GET /accounts/{id}/cards` | `200`, lista, de la más reciente a la más antigua |
| `GET /cards/{cardId}` | `200`, tarjeta |
| `POST /cards/{cardId}/block` | `200`, tarjeta |
| `POST /cards/{cardId}/unblock` | `200`, tarjeta |
| `POST /cards/{cardId}/cancel` | `200`, tarjeta |

### Respuestas

Emisión:

```json
{
  "id": "0f6f7a52-5f0e-4d43-9d0c-2f3f7f6b8a10",
  "accountId": "7b0c3c52-6a54-4a43-9f0e-0d6f0f3a1c11",
  "holderName": "Ana Pérez",
  "cardNumber": "9999991234567893",
  "maskedNumber": "**** **** **** 7893",
  "expiresOn": "2031-12-31",
  "status": "ACTIVE",
  "createdAt": "2026-12-27T15:04:05Z"
}
```

Tarjeta: los mismos campos, sin `cardNumber`.

Lista, sin paginar porque una cuenta acumula muy pocas tarjetas:

```json
{ "items": [] }
```

### Errores nuevos

| Estado | `code` | Cuándo |
|---|---|---|
| `404` | `CARD_NOT_FOUND` | La tarjeta no existe |
| `422` | `ACTIVE_CARD_EXISTS` | La cuenta ya tiene una tarjeta `ACTIVE` o `BLOCKED` |
| `422` | `CARD_CANCELLED` | Se intenta bloquear o desbloquear una tarjeta cancelada |

Una cuenta inexistente responde `404 ACCOUNT_NOT_FOUND` al emitir y al listar.
Un identificador mal formado responde `400 VALIDATION_ERROR`.

## 6. Tests

- **Unitarios:** dígito Luhn, formato y enmascarado del número, huella, fecha de
  vencimiento y las nueve combinaciones de la tabla de estados.
- **Web:** cada endpoint y cada error de la sección 5, y que `cardNumber` solo
  aparezca al emitir.
- **Integración**, con Testcontainers y PostgreSQL 18:
  1. Diez emisiones simultáneas en una cuenta dan una tarjeta y nueve
     `ACTIVE_CARD_EXISTS`.
  2. Tras cancelar se puede emitir otra, y la lista muestra ambas.
  3. El número completo no aparece en ninguna columna de `card`.
  4. La base de datos rechaza una segunda tarjeta vigente, una huella repetida
     y un estado no válido.

El README añade `CARD_FINGERPRINT_KEY` y un recorrido de tarjetas con `curl`.

## 7. Límite conocido

Si se pierde la respuesta de emisión, el número no se puede recuperar: hay que
cancelar la tarjeta y emitir otra.
