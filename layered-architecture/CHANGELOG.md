# Changelog

Formato basado en [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/).
El proyecto sigue [SemVer](https://semver.org/lang/es/).

## [Unreleased]

### Changed

- El proyecto pasa a la carpeta `layered-architecture` del repositorio. La API no cambia.

## [0.2.3] - 2026-12-31

### Fixed

- Las tarjetas creadas en el mismo instante aparecen siempre en el mismo orden.
- Si dos emisiones simultáneas generan el mismo número de tarjeta, una usa otro número
  en lugar de responder `500`.

## [0.2.2] - 2026-12-31

### Added

- Entorno de Postman para la API en local.

### Fixed

- El correo con una sola letra antes de la `@` ya no se puede deducir de su versión
  enmascarada: se muestra como `***@example.com`.
- La lista de cuentas de un cliente se envía con `Cache-Control: no-store`.
- El JSON mal formado responde siempre sin `errors`, también si antes hay un campo
  con un tipo incorrecto o si sobra contenido al final.
- La colección de Postman funciona también con una cuenta en dólares o con una tarjeta
  que se canceló fuera de Postman.
- Al generar la colección, un endpoint cuya petición no se puede crear bien hace fallar
  el test con un mensaje que dice qué falta.

## [0.2.1] - 2026-12-30

### Added

- Datos de prueba en Swagger UI para las peticiones y las respuestas.
- Colección de Postman con pre-request y post-response en cada petición. Se genera
  desde OpenAPI, y un test avisa y la actualiza cuando cambia la API.

## [0.2.0] - 2026-12-30

### Added

- Clientes: alta, consulta, cambio de celular y correo, y lista de sus cuentas. El
  documento no se repite y los datos personales se muestran enmascarados.

### Changed

- **Incompatible:** `POST /api/v1/accounts` exige `customerId` e ignora `holderName`.
  Para adaptarse, crea el cliente con `POST /api/v1/customers` y envía su `id`. Las
  cuentas existentes siguen funcionando sin cliente.
- Los errores `400` indican el campo también cuando el dato tiene un tipo incorrecto,
  por ejemplo un importe numérico o un identificador mal formado en una transferencia.

## [0.1.0] - 2026-12-30

Primera versión.

### Added

- Cuentas en soles o dólares: apertura y consulta del saldo.
- Depósitos, retiros y transferencias entre cuentas de la misma moneda, sin saldo
  negativo tampoco con operaciones simultáneas.
- Historial de movimientos paginado.
- Tarjetas de débito: emisión, consulta, bloqueo, desbloqueo y cancelación, con una
  sola tarjeta vigente por cuenta. El número completo solo se muestra al emitir.
- `CARD_FINGERPRINT_KEY`, la clave de la huella de los números de tarjeta. La
  aplicación avisa al arrancar si se usa la clave pública de la demo.
- Errores en `application/problem+json` con un campo `code` estable.
- Documentación OpenAPI y Swagger UI, con los errores `400`, `404` y `422` de cada
  operación.
