# API de cuenta bancaria

API REST de demostración: registra clientes y abre cuentas a su nombre, deposita,
retira, transfiere entre cuentas de la misma moneda, consulta los movimientos y
emite tarjetas de débito.

No incluye autenticación: cualquiera que conozca el `id` de un cliente puede ver
sus datos enmascarados y sus cuentas, cambiar su contacto y abrir cuentas a su
nombre. Usa solo datos ficticios.

Está organizada por capas (`web`, `application`, `domain`). Ejecuta todos los comandos dentro de esta
carpeta, `layered-architecture`.

## Requisitos

- JDK 21 o posterior
- Docker en marcha (PostgreSQL en local y tests de integración)

## Arranque

```bash
docker compose up -d --wait
./mvnw spring-boot:run
```

- API: `http://localhost:8080/api/v1`
- Swagger UI: `http://localhost:8080/swagger-ui.html`, con datos de prueba ya escritos.
  Los `id` se copian de las respuestas anteriores.

Usa `http://`: la API no habla HTTPS.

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
./mvnw verify    # todos; necesita Docker, bash y curl
```

## Recorrido con curl

```bash
API=http://localhost:8080/api/v1
post() { curl -sS -H 'Content-Type: application/json' -d "$2" "$API$1"; }
id_of() { sed -E 's/.*"id":"([^"]+)".*/\1/'; }

# Registrar dos clientes ficticios y abrirles una cuenta en soles
customer() { post /customers "{\"documentType\":\"DNI\",\"documentNumber\":\"$1\",\"firstNames\":\"$2\",\"lastNames\":\"$3\",\"phone\":\"$4\",\"email\":\"$5\"}" | id_of; }
CLI_ANA=$(customer 00000001 Ana Pérez 987654321 ana@example.com)
CLI_LUIS=$(customer 00000002 Luis Soto 912345678 luis@example.com)
ANA=$(post /accounts "{\"customerId\":\"$CLI_ANA\",\"currency\":\"PEN\"}" | id_of)
LUIS=$(post /accounts "{\"customerId\":\"$CLI_LUIS\",\"currency\":\"PEN\"}" | id_of)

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

# Cuentas de Ana y cambio de su contacto
curl -sS "$API/customers/$CLI_ANA/accounts"; echo
curl -sS -X PUT -H 'Content-Type: application/json' \
  -d '{"phone":"911222333","email":"ana.nueva@example.com"}' "$API/customers/$CLI_ANA/contact"; echo
```

## Colección de Postman

Importa en Postman estos dos archivos y elige el entorno «Cuenta bancaria - local»:

- `postman/bank-account-api.postman_collection.json`: las peticiones, con sus scripts.
- `postman/local.postman_environment.json`: la dirección de la API, en `baseUrl`. Para
  otro servidor, duplica el entorno y cambia ese valor.

La carpeta `postman/scripts` no se importa: la colección ya incluye su contenido.

Cada petición funciona por separado y se puede repetir: su pre-request crea el
cliente, la cuenta, el saldo o la tarjeta que falten, y su post-response comprueba la
respuesta y guarda el `id` para las demás, en las variables de la colección.

Para ejecutarla entera desde la terminal, con la API en marcha y Node.js instalado:

```bash
npx newman run postman/bank-account-api.postman_collection.json
```

Crea clientes, cuentas y movimientos de prueba en la base de datos que use la API. La
petición que emite una tarjeta cancela antes la vigente de esa cuenta.

### Al añadir o cambiar un endpoint

La colección se genera desde OpenAPI; no la edites a mano.

1. Pon `@Schema(example = "...")` en los campos nuevos. Es también el dato de prueba
   que muestra Swagger UI.
2. Ejecuta `./mvnw verify`. Si la colección no está al día, el test
   `PostmanCollectionIT` la actualiza y falla una vez; revisa el cambio y repite.
3. Si el endpoint necesita pasos propios, añádelos en
   `postman/scripts/<método>-<ruta>.pre-request.js` o `.post-response.js`, por ejemplo
   `post-accounts-id-cards.pre-request.js`, y repite el paso 2.
4. Si usa el `id` de un recurso nuevo, añade cómo crearlo en `prerequisites`, en
   `postman/scripts/collection.pre-request.js`. Por ejemplo, `/branches/{id}` necesita
   `branchId`.

Si el test no puede crear la petición, falla y dice qué falta. No admite cuerpos que no
sean JSON, como subir un archivo, ni parámetros en cookies.

## Reglas principales

- Cada cuenta nueva pertenece a un cliente. Las anteriores siguen funcionando sin
  cliente.
- No puede haber dos clientes con el mismo tipo y número de documento.
- El documento, el celular y el correo se muestran siempre enmascarados.
- Los importes se envían como texto (`"150.00"`), con 12 enteros y 2 decimales
  como máximo. Nunca se redondean.
- El saldo no puede quedar negativo, tampoco con operaciones simultáneas.
- Cada cuenta tiene como máximo una tarjeta vigente, activa o bloqueada.
  Cancelarla es definitivo y permite emitir otra.
- El número completo de la tarjeta no se guarda. Si se pierde la respuesta de
  emisión, hay que cancelar la tarjeta y emitir otra.
- Los errores usan `application/problem+json` con un campo `code` estable.

## Límites conocidos

Si se reintenta tras un corte de red la apertura de una cuenta, un depósito, un
retiro o una transferencia, la operación puede duplicarse. La mejora prevista es
una cabecera `Idempotency-Key`.

Las tarjetas no se duplican: reintentar una emisión responde
`422 ACTIVE_CARD_EXISTS`, y repetir un bloqueo, desbloqueo o cancelación no cambia
nada. Si se perdió la respuesta de emisión, `GET /api/v1/accounts/{id}/cards` da el
`id` de la tarjeta que hay que cancelar.

Los clientes tampoco se duplican: repetir un alta responde
`422 CUSTOMER_ALREADY_EXISTS`, pero sin devolver el `id`, y la API no permite
recuperarlo. Por eso, para repetir el recorrido hay que cambiar los documentos o
empezar con la base de datos vacía.
