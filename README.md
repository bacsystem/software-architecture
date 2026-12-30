# API de cuenta bancaria

API REST de demostración: abre cuentas, deposita, retira, transfiere entre
cuentas de la misma moneda, consulta los movimientos y emite tarjetas de débito.
No incluye autenticación.

## Requisitos

- JDK 21 o posterior
- Docker en marcha (PostgreSQL en local y tests de integración)

## Arranque

```bash
docker compose up -d --wait
./mvnw spring-boot:run
```

- API: `http://localhost:8080/api/v1`
- Swagger UI: `http://localhost:8080/swagger-ui.html`

Si el puerto 5432 está ocupado, elige otro antes de arrancar, en la misma
terminal: `export DB_PORT=55432`. Lo usan tanto Docker Compose como la API.

Para usar otra base de datos, define `DB_URL`, `DB_USERNAME` y `DB_PASSWORD`.
`docker compose down` detiene PostgreSQL; con `-v` también borra los datos.

Fuera de la demo, define `CARD_FINGERPRINT_KEY` con un valor secreto. Es la clave
de la huella que detecta números de tarjeta repetidos; si la cambias, los números
anteriores dejan de detectarse. Con la clave de la demo, que es pública, quien
acceda a la tabla `card` podría deducir los números completos; la API lo avisa en
el log al arrancar.

## Tests

```bash
./mvnw test      # unitarios y web, sin Docker
./mvnw verify    # todos; necesita Docker
```

## Recorrido con curl

```bash
API=http://localhost:8080/api/v1
post() { curl -sS -H 'Content-Type: application/json' -d "$2" "$API$1"; }
id_of() { sed -E 's/.*"id":"([^"]+)".*/\1/'; }

# Abrir dos cuentas en soles
ANA=$(post /accounts '{"holderName":"Ana Pérez","currency":"PEN"}' | id_of)
LUIS=$(post /accounts '{"holderName":"Luis Soto","currency":"PEN"}' | id_of)

# Depositar, retirar y transferir
post "/accounts/$ANA/deposits" '{"amount":"150.00"}'; echo
post "/accounts/$ANA/withdrawals" '{"amount":"30.00"}'; echo
post /transfers "{\"sourceAccountId\":\"$ANA\",\"targetAccountId\":\"$LUIS\",\"amount\":\"50.00\"}"; echo

# Saldo de Ana (70.00) y su historial
curl -sS "$API/accounts/$ANA"; echo
curl -sS "$API/accounts/$ANA/movements?page=0&size=20"; echo

# Error de negocio: 422 INSUFFICIENT_FUNDS
post "/accounts/$ANA/withdrawals" '{"amount":"1000.00"}'; echo

# Emitir una tarjeta: el número completo solo se muestra aquí
CARD=$(post "/accounts/$ANA/cards" '' | tee /dev/stderr | id_of); echo

# Bloquear, desbloquear y cancelar
post "/cards/$CARD/block" ''; echo
post "/cards/$CARD/unblock" ''; echo
post "/cards/$CARD/cancel" ''; echo

# Tarjetas de la cuenta, con el número enmascarado
curl -sS "$API/accounts/$ANA/cards"; echo
```

## Reglas principales

- Los importes se envían como texto (`"150.00"`), con 12 enteros y 2 decimales
  como máximo. Nunca se redondean.
- El saldo no puede quedar negativo, tampoco con operaciones simultáneas.
- Cada cuenta tiene como máximo una tarjeta vigente, activa o bloqueada.
  Cancelarla es definitivo y permite emitir otra.
- El número completo de la tarjeta no se guarda. Si se pierde la respuesta de
  emisión, hay que cancelar la tarjeta y emitir otra.
- Los errores usan `application/problem+json` con un campo `code` estable.

## Límite conocido

Si un cliente reintenta tras un corte de red la apertura de una cuenta, un
depósito, un retiro o una transferencia, la operación puede duplicarse. La mejora
prevista es una cabecera `Idempotency-Key`.

Las tarjetas no se duplican: reintentar una emisión responde
`422 ACTIVE_CARD_EXISTS`, y repetir un bloqueo, desbloqueo o cancelación no cambia
nada. Si se perdió la respuesta de emisión, `GET /api/v1/accounts/{id}/cards` da el
`id` de la tarjeta que hay que cancelar.
