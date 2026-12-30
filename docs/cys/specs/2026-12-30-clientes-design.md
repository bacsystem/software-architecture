# Clientes: diseño

- Fecha: 2026-12-30
- Rama de integración: `feature/clientes` (base: `develop`)
- Amplía: `docs/cys/specs/2026-12-27-api-cuenta-bancaria-design.md`, que dejaba la
  gestión de clientes fuera de alcance
- Versión prevista: `0.2.0`, porque la apertura de cuentas cambia de forma
  incompatible

## 1. Objetivo

Registrar a las personas como clientes y abrir las cuentas a su nombre, para
saber quién es el titular de cada una y ver todas las suyas.

Se considera lograda cuando:

- Toda cuenta nueva tiene un cliente existente, y la base de datos también lo
  exige.
- Nunca hay dos clientes con el mismo tipo y número de documento, tampoco con
  altas simultáneas.
- Las cuentas anteriores siguen funcionando sin cliente.
- `./mvnw verify` termina en verde.

### Fuera de alcance

Autenticación, validación del documento con RENIEC, dirección, baja de clientes,
búsqueda por documento, corrección de nombres o documento, y vinculación de las
cuentas anteriores a un cliente. Sin autenticación, vincular permitiría
atribuirse una cuenta ajena.

## 2. Arquitectura

Se mantienen el stack, las capas y las convenciones actuales, sin dependencias
nuevas:

- `domain`: entidad `Customer`, tipo de documento, normalización y enmascarado,
  y repositorio.
- `application`: `CustomerService`; `AccountService` abre la cuenta a partir del
  cliente.
- `web`: `CustomerController`, sus DTO y los errores nuevos, también en OpenAPI
  con `@ApiErrors`.

La migración `V3` crea la tabla y modifica `account`. `V1` y `V2` no se tocan.

## 3. Modelo de datos

### `customer`

Todas las columnas son no nulas.

| Columna | Tipo | Reglas |
|---|---|---|
| `id` | `UUID` | Clave primaria |
| `document_type` | `VARCHAR(8)` | `CHECK` en `DNI`, `CE`, `PASSPORT` |
| `document_number` | `VARCHAR(12)` | `CHECK` del formato según el tipo (sección 4) |
| `first_names` | `VARCHAR(50)` | |
| `last_names` | `VARCHAR(60)` | |
| `phone` | `VARCHAR(16)` | `CHECK (phone ~ '^\+519[0-9]{8}$')` |
| `email` | `VARCHAR(254)` | |
| `created_at` | `TIMESTAMPTZ` | |

Restricción única en `(document_type, document_number)`.

### `account`

| Columna nueva | Tipo | Reglas |
|---|---|---|
| `customer_id` | `UUID` | Clave foránea a `customer`; nula solo en cuentas anteriores |
| `legacy_holder` | `BOOLEAN` | No nula. `true` en las filas que existían al migrar; `false` por defecto después |

- `CHECK (customer_id IS NOT NULL OR legacy_holder)`: una cuenta nueva sin
  cliente se rechaza.
- No se usa `CHECK (customer_id IS NOT NULL) NOT VALID`: PostgreSQL lo evalúa en
  cada `UPDATE`, y el primer depósito en una cuenta anterior fallaría.
- `legacy_holder` no se mapea en JPA.
- Índice en `(customer_id, created_at DESC, id DESC)` para la lista.

## 4. Reglas de negocio

### Datos del cliente

Todos son obligatorios. Primero se normalizan y después se validan.

| Dato | Normalización | Validación |
|---|---|---|
| DNI | Sin espacios en los extremos | 8 dígitos; conserva los ceros iniciales |
| Carné de extranjería (`CE`) | Igual, en mayúsculas | 9 a 12 letras o dígitos ASCII |
| Pasaporte (`PASSPORT`) | Igual, en mayúsculas | 6 a 12 letras o dígitos ASCII |
| Nombres | Sin espacios en los extremos | Reglas actuales de `holderName`; máximo 50 |
| Apellidos | Sin espacios en los extremos | Reglas actuales de `holderName`; máximo 60 |
| Celular | Sin espacios ni guiones; admite el prefijo `+51` | 9 dígitos que empiezan por 9; se guarda como `+519########` |
| Correo | Sin espacios en los extremos | Formato válido; máximo 254 |

- Las mayúsculas no dependen del idioma del sistema (`Locale.ROOT`).
- Los formatos de `CE` y `PASSPORT` son un supuesto pendiente de confirmar con el
  cliente final.
- El celular y el correo pueden repetirse: no se verifican, y si fueran únicos
  cualquiera podría ocupar los de otra persona.
- Documento, nombres, apellidos y celular deben llegar como texto; un número JSON
  se rechaza.

### Alta

El mismo tipo y número de documento, tras normalizar, da `CUSTOMER_ALREADY_EXISTS`
y no altera al cliente existente. El mismo número con otro tipo se acepta.

No hay una fila previa que bloquear, así que se inserta con
`INSERT … ON CONFLICT (document_type, document_number) DO NOTHING`. Si no se
insertó ninguna fila, se devuelve el error de negocio.

### Contacto

Se cambian celular y correo a la vez. Documento, nombres y apellidos no cambian.

### Cuentas

- La apertura exige un cliente existente. Un cliente puede tener varias cuentas,
  también de la misma moneda. El titular de una cuenta no cambia.
- `holder_name` copia `nombres + " " + apellidos` al abrir. Caben 111 caracteres
  como máximo en los 120 de la columna. Las tarjetas siguen copiándolo de la
  cuenta.
- Las cuentas anteriores conservan su nombre, saldo y movimientos, y admiten las
  mismas operaciones que antes.

## 5. API

Prefijo `/api/v1`.

| Método y ruta | Entrada | Éxito |
|---|---|---|
| `POST /customers` | `documentType`, `documentNumber`, `firstNames`, `lastNames`, `phone`, `email` | `201`, `Location: /api/v1/customers/{id}`, cliente |
| `GET /customers/{id}` | | `200`, cliente |
| `PUT /customers/{id}/contact` | `phone`, `email` | `200`, cliente |
| `GET /customers/{id}/accounts` | | `200`, lista, de la más reciente a la más antigua |
| `POST /accounts` | `customerId`, `currency` | `201`, `Location`, cuenta |

`POST /accounts` deja de usar `holderName`: si se envía, se ignora.

### Respuestas

Cliente, siempre con `Cache-Control: no-store`:

```json
{
  "id": "3d2f7c1e-8b0a-4f55-9a53-1c7e2b9d4f60",
  "documentType": "DNI",
  "maskedDocumentNumber": "*****678",
  "firstNames": "Ana",
  "lastNames": "Pérez",
  "maskedPhone": "******321",
  "maskedEmail": "a***@example.com",
  "createdAt": "2026-12-30T15:04:05Z"
}
```

- Documento: solo los 3 últimos caracteres; el resto, un `*` por carácter.
- Celular: los 9 dígitos nacionales, con solo los 3 últimos visibles.
- Correo: la primera letra, `***` y el dominio. Si antes de la `@` solo hay una
  letra, tampoco se muestra: `***@example.com`.

Lista de cuentas, sin paginar, como la de tarjetas, también con
`Cache-Control: no-store`. Cada elemento es la respuesta de cuenta actual:

```json
{ "items": [] }
```

La respuesta de cuenta no cambia y **no incluye `customerId`**: quien conoce una
cuenta para transferirle dinero llegaría a los datos de su titular.

### Errores nuevos

| Estado | `code` | Cuándo |
|---|---|---|
| `404` | `CUSTOMER_NOT_FOUND` | El cliente no existe, también al abrir una cuenta |
| `422` | `CUSTOMER_ALREADY_EXISTS` | Ya hay un cliente con ese tipo y número de documento |

Los datos ausentes o no válidos responden `400 VALIDATION_ERROR` e indican el
campo. Si `documentType` no es válido, no se evalúa el formato de
`documentNumber`.

El campo también se indica cuando el dato tiene un tipo incorrecto, como un número
en lugar de texto o un UUID mal formado. Esto se aplica a toda la API, incluidos
los importes y las transferencias, que hasta ahora no lo indicaban. El JSON mal
formado sigue respondiendo sin `errors`.

## 6. Datos personales

- Los mensajes de error y las excepciones no incluyen documento, celular, correo
  ni el `id` del cliente existente.
- `toString()` de la entidad, las peticiones y las respuestas omite esos datos.
- PostgreSQL incluye valores de la fila en el detalle de algunos errores. El
  driver se configura con `logServerErrorDetail=false`, también al definir
  `DB_URL`, y un test comprueba que el documento no llega al log.
- README, ejemplos y tests usan solo datos ficticios.

## 7. Criterios de aceptación

### Clientes

1. Crear un cliente válido devuelve su `id`; consultarlo devuelve los mismos datos
   enmascarados.
2. Los datos se normalizan según la sección 4 antes de validar y guardar.
3. Un campo ausente, vacío o no válido se rechaza indicando el campo, sin crear
   nada.
4. Repetir un documento, también variando espacios o mayúsculas, se rechaza sin
   alterar al cliente existente. El mismo número con otro tipo se acepta.
5. Diez altas simultáneas del mismo documento crean un cliente y dan nueve
   `CUSTOMER_ALREADY_EXISTS`.
6. Consultar, actualizar o listar las cuentas de un cliente inexistente da
   `CUSTOMER_NOT_FOUND`.
7. Actualizar el contacto cambia celular y correo; documento, nombres y apellidos
   no cambian aunque se envíen.
8. Ninguna respuesta ni línea de log contiene documento, celular o correo
   completos.

### Cuentas

9. Abrir con `customerId` y moneda crea la cuenta con saldo 0 y `holderName` igual
   a «nombres apellidos».
10. Sin `customerId`, o con uno mal formado, se rechaza aunque se envíe
    `holderName`.
11. Con un cliente inexistente se responde `CUSTOMER_NOT_FOUND` y no se crea la
    cuenta.
12. Un cliente puede abrir dos cuentas de la misma moneda.
13. La lista contiene solo las cuentas del cliente, de la más reciente a la más
    antigua; sin cuentas, sale vacía.

### Compatibilidad

14. Una cuenta anterior a `V3` conserva titular, número, saldo y movimientos, y
    admite depósitos, retiros, transferencias y tarjetas.
15. La base de datos rechaza una cuenta nueva sin cliente.
16. En las cuentas nuevas, el dinero y las tarjetas se comportan igual que hoy.
17. OpenAPI documenta las rutas nuevas y sus errores.

## 8. Tests

- **Unitarios:** normalización, formatos por tipo, enmascarado y nombre del
  titular.
- **Web:** cada endpoint y error de la sección 5, y `Cache-Control`.
- **Integración**, con Testcontainers y PostgreSQL 18: restricciones de `V3`,
  altas simultáneas, flujo completo, ausencia de datos personales en el log y
  migración.
- **Migración:** migrar hasta `V2`, insertar una cuenta, aplicar `V3` y depositar
  en ella.

Los tests actuales que abren cuentas con `holderName` o las insertan por SQL se
adaptan sin perder los casos que cubren; los de validación del nombre pasan a
clientes.

El README actualiza el recorrido con `curl`: primero se crean los clientes y
después sus cuentas. El CHANGELOG describe en `[Unreleased]` el cambio
incompatible y cómo adaptarse: crear el cliente y enviar `customerId` en lugar de
`holderName`.

## 9. Límites conocidos

- Si se pierde el `id` de un cliente, la API no permite recuperarlo. Reintentar un
  alta tras un corte de red responde `CUSTOMER_ALREADY_EXISTS` sin devolverlo.
- Ese error revela que un documento está registrado.
- El pasaporte no guarda el país emisor: dos países con el mismo número chocarían.
- La API no permite comprobar los valores completos guardados.
- Sin autenticación, cualquiera puede consultar o cambiar el contacto de un
  cliente si conoce su `id`.

## Architecture notes (architect)

- `holder_name` se copia para leer igual las cuentas nuevas y las anteriores, sin
  join. Si más adelante se permite corregir nombres, habrá que decidir si el
  cambio llega a las cuentas; la tarjeta debe conservar lo emitido.
- Se descartó capturar `DataIntegrityViolationException` en el alta: obliga a
  distinguir restricciones y el error incluye el documento.
- Se descartó exigir el cliente solo en Java: es más simple, pero permite
  inserciones no válidas por SQL.
- `PUT` en contacto evita la ambigüedad de `PATCH` entre un campo ausente y uno
  nulo.
- El `architect` propuso paginar las cuentas de un cliente; se sigue la
  recomendación del `po` de no hacerlo.
- El P2P y el embosado quedan abiertos. El P2P necesitará su propia vinculación
  entre celular verificado, moneda y cuenta. El embosado aprovechará los nombres y
  apellidos separados.
