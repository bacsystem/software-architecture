# API de cuenta bancaria

API REST de demostración: abre cuentas, deposita, retira, transfiere entre
cuentas de la misma moneda y consulta los movimientos. No incluye autenticación.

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
```

## Reglas principales

- Los importes se envían como texto (`"150.00"`), con 12 enteros y 2 decimales
  como máximo. Nunca se redondean.
- El saldo no puede quedar negativo, tampoco con operaciones simultáneas.
- Los errores usan `application/problem+json` con un campo `code` estable.

## Límite conocido

Si un cliente reintenta un `POST` tras un corte de red, la operación puede
duplicarse. La mejora prevista es una cabecera `Idempotency-Key`.
