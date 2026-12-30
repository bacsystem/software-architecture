# Changelog

Formato basado en [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/).
El proyecto sigue [SemVer](https://semver.org/lang/es/).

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
