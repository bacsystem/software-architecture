# Changelog

Formato basado en [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/).
El proyecto sigue [SemVer](https://semver.org/lang/es/).

## [0.1.0] - 2026-12-31

### Added

- El banco de `layered-architecture`, rehecho con Domain-Driven Design en tres contextos: Clientes, Cuentas y Tarjetas.
- Suspender y reactivar clientes. Suspender congela sus cuentas y bloquea sus tarjetas.
- Congelar, descongelar y cerrar cuentas. La tarjeta sigue el estado de su cuenta.
- Límite diario de salidas por cuenta y moneda, configurable.
- Motivos de congelamiento y de bloqueo en las respuestas de cuentas y tarjetas.
- `503 TEMPORARILY_UNAVAILABLE` cuando otra operación tiene bloqueados los datos demasiado tiempo o no hay conexión
  libre con la base.
- Colección y entorno de Postman propios, generados desde OpenAPI.
