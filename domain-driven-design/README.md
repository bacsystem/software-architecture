# API del banco con Domain-Driven Design

> **Sin autenticación.** Cualquiera que pueda llamar a la API y conozca un `id` puede ver los datos
> enmascarados de un cliente, mover el dinero de una cuenta, suspender, congelar o cerrar. Es un proyecto para
> aprender: usa solo datos ficticios y no lo publiques en una red.

El mismo banco que [`layered-architecture`](../layered-architecture), rehecho con Domain-Driven Design (DDD):
clientes, cuentas con límite diario, transferencias y tarjetas de débito. Son dos proyectos independientes: cada
uno tiene su código, su base de datos y su colección de Postman.

**Para aprender DDD, empieza por la [documentación](docs/README.md):** conceptos, lenguaje ubicuo, mapa de contextos
y modelo, con diagramas y enlaces al código.

## Cómo está organizado

| Contexto | Paquete | De qué se ocupa |
|---|---|---|
| Clientes | `com.example.bank.customers` | Identidad, contacto y suspensión |
| Cuentas | `com.example.bank.accounts` | Dinero, límite diario, congelar y cerrar. Es el contexto principal |
| Tarjetas | `com.example.bank.cards` | Emisión, bloqueo y cancelación |

Cada contexto tiene cuatro capas: `web`, `application`, `domain` e `infrastructure`. `shared` contiene lo técnico
que usan todos. Un test, `ArchitectureTest`, falla si un contexto usa algo que el mapa no permite.

## Requisitos

- JDK 21 o posterior
- Docker en marcha (tests de integración, y PostgreSQL si no tienes un servidor)

Ejecuta todos los comandos dentro de esta carpeta, `domain-driven-design`.

## Arranque

La API usa el puerto 8081, para poder tener en marcha a la vez la de `layered-architecture`. Comprueba que esté libre;
si este comando no muestra nada, lo está:

```bash
lsof -nP -iTCP:8081 -sTCP:LISTEN
```

Después prepara la base de datos `bank_ddd` de una de estas dos formas.

**Con un servidor PostgreSQL que ya tengas**, por ejemplo el de `layered-architecture`. Crea solo la base; las
tablas las crea la API al arrancar:

```bash
docker exec <contenedor> createdb -U bank bank_ddd
export DB_PORT=5432    # el puerto de ese servidor
```

No ejecutes `docker compose down -v` en el proyecto dueño de ese servidor: borra el volumen, y con él **todas** sus
bases, también esta.

**Con un servidor propio**, si no tienes otro. Si el puerto 5432 está ocupado, elige antes otro con
`export DB_PORT=55433`:

```bash
docker compose up -d --wait
```

Y arranca la API en la misma terminal:

```bash
./mvnw spring-boot:run
```

- API: `http://localhost:8081/api/v1`
- Swagger UI: `http://localhost:8081/swagger-ui.html`, con datos de prueba ya escritos.
  Los `id` se copian de las respuestas anteriores.

Usa `http://`: la API no habla HTTPS.

## Configuración

| Variable | Por defecto | Para qué |
|---|---|---|
| `SERVER_PORT` | `8081` | Puerto de la API |
| `DB_PORT` | `5432` | Puerto de PostgreSQL en `localhost` |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | base `bank_ddd`, usuario y clave `bank` | Otra base de datos |
| `DB_POOL_SIZE` | `10` | Conexiones simultáneas a la base |
| `DB_LOCK_TIMEOUT_MS` | `5000` | Espera máxima por una fila bloqueada; después responde `503` |
| `DAILY_LIMIT_PEN`, `DAILY_LIMIT_USD` | `5000.00`, `1500.00` | Dinero que puede salir de cada cuenta al día |
| `CARD_FINGERPRINT_KEY` | clave pública de la demo | Clave de la huella que detecta números de tarjeta repetidos |

Fuera de la demo, define `CARD_FINGERPRINT_KEY` con un valor secreto. Con la clave de la demo, que es pública, quien
acceda a la tabla `cards.card` podría deducir los números completos; la API lo avisa en el log al arrancar. Si la
cambias, los números anteriores dejan de detectarse.

## Tests

```bash
./mvnw test      # unitarios, web y arquitectura, sin Docker
./mvnw verify    # todos; necesita Docker, bash y curl
```

## Recorrido con curl

```bash
API=http://localhost:8081/api/v1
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

# Bloquear la tarjeta y desbloquearla
post "/cards/$CARD/block" ''; echo
post "/cards/$CARD/unblock" ''; echo

# Congelar la cuenta: la tarjeta se bloquea sola y no sale dinero (422 ACCOUNT_FROZEN)
post "/accounts/$ANA/freeze" ''; echo
curl -sS "$API/cards/$CARD"; echo
post "/accounts/$ANA/withdrawals" '{"amount":"10.00"}'; echo
post "/accounts/$ANA/unfreeze" ''; echo

# Límite diario de 5000.00: hoy ya salieron 80.00, así que caben 4920.00 y ni un céntimo más
post "/accounts/$ANA/deposits" '{"amount":"6000.00"}'; echo
post "/accounts/$ANA/withdrawals" '{"amount":"4920.00"}'; echo
post "/accounts/$ANA/withdrawals" '{"amount":"0.01"}'; echo

# Suspender a Ana congela sus cuentas y bloquea sus tarjetas; reactivarla lo deshace
post "/customers/$CLI_ANA/suspend" ''; echo
curl -sS "$API/customers/$CLI_ANA/accounts"; echo
curl -sS "$API/cards/$CARD"; echo
post "/customers/$CLI_ANA/reactivate" ''; echo

# Cerrar la cuenta de Luis: antes hay que vaciarla (422 ACCOUNT_NOT_EMPTY)
post "/accounts/$LUIS/close" ''; echo
post "/accounts/$LUIS/withdrawals" '{"amount":"50.00"}'; echo
post "/accounts/$LUIS/close" ''; echo

# Cancelar la tarjeta y ver las de la cuenta, con el número enmascarado
post "/cards/$CARD/cancel" ''; echo
curl -sS "$API/accounts/$ANA/cards"; echo

# Cambiar el contacto de Ana
curl -sS -X PUT -H 'Content-Type: application/json' \
  -d '{"phone":"911222333","email":"ana.nueva@example.com"}' "$API/customers/$CLI_ANA/contact"; echo
```

## Colección de Postman

Importa en Postman estos dos archivos y elige el entorno «Banco DDD - local»:

- `postman/bank-ddd.postman_collection.json`: las peticiones, con sus scripts.
- `postman/local.postman_environment.json`: la dirección de la API, en `baseUrl`. Para
  otro servidor, duplica el entorno y cambia ese valor.

La carpeta `postman/scripts` no se importa: la colección ya incluye su contenido.

Cada petición funciona por separado y se puede repetir: su pre-request crea el
cliente, la cuenta, el saldo o la tarjeta que falten, y su post-response comprueba la
respuesta y guarda el `id` para las demás, en las variables de la colección.

Para ejecutarla entera desde la terminal, con la API en marcha y Node.js instalado:

```bash
npx newman run postman/bank-ddd.postman_collection.json
```

Crea clientes, cuentas y movimientos de prueba en la base de datos que use la API. Algunas
peticiones comprueban además una regla y dejan los datos como estaban: tras suspender, reactivan
al cliente, y tras congelar, descongelan la cuenta. La que emite una tarjeta cancela antes la
vigente de esa cuenta. La comprobación del límite diario supone el límite por defecto.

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

- Un cliente suspendido no abre cuentas, y las que tiene quedan congeladas.
- De una cuenta congelada no sale dinero, pero puede recibirlo. Una cerrada no admite operaciones.
- Solo se cierra una cuenta activa y con saldo 0.00. Su tarjeta se cancela.
- Retiros y transferencias enviadas comparten un límite diario por cuenta. El día empieza a medianoche en Lima.
- Una cuenta o una tarjeta puede estar parada por varios motivos a la vez, y solo vuelve a estar activa cuando no
  queda ninguno. Las respuestas los muestran en `freezeReasons` y `blockReasons`.
- Repetir suspender, congelar, bloquear, cerrar o cancelar responde `200` sin cambiar nada.
- El documento, el celular y el correo se muestran siempre enmascarados, y el número completo de la tarjeta, solo al
  emitirla.
- Los importes se envían como texto (`"150.00"`), con 12 enteros y 2 decimales como máximo. Nunca se redondean.
- Los errores usan `application/problem+json`, y los del negocio llevan un campo `code` estable. `503
  TEMPORARILY_UNAVAILABLE` significa que otra operación tenía bloqueados los datos o que no había conexión libre con la
  base: no cambió nada y se puede reintentar.

## Límites conocidos

- No hay autenticación ni permisos, como se avisa al principio. Antes de un uso real habría que añadirlos y comprobar
  que cada cuenta pertenece a quien la usa.
- `freezeReasons` revela a quien conozca el `id` de una cuenta que su titular está suspendido.
- Repetir una apertura de cuenta, un depósito, un retiro o una transferencia tras un corte de red puede duplicar la
  operación. Falta una clave de idempotencia.
- No se pueden revertir operaciones confirmadas.
- No se guarda quién congeló o bloqueó, ni cuándo.
- Un fallo en Tarjetas impide congelar o cerrar la cuenta. Es el precio de hacerlo todo en una transacción.
- Repetir el alta de un cliente responde `422 CUSTOMER_ALREADY_EXISTS` sin su `id`, y la API no permite recuperarlo.
  Para repetir el recorrido con curl, cambia los documentos.
