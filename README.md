# Arquitectura de software

El mismo banco, implementado con varias arquitecturas, para aprender cómo se aplica cada una y compararlas.
Cada carpeta es un proyecto independiente, con su código, sus tests y su documentación.

| Arquitectura | Carpeta | Documentación | Colección de Postman |
|---|---|---|---|
| Por capas | [`layered-architecture`](layered-architecture) | [README](layered-architecture/README.md) | [`bank-account-api`](layered-architecture/postman/bank-account-api.postman_collection.json) |
| Domain-Driven Design | [`domain-driven-design`](domain-driven-design) | [README](domain-driven-design/README.md) y [guía de DDD](domain-driven-design/docs/README.md) | [`bank-ddd`](domain-driven-design/postman/bank-ddd.postman_collection.json) |

Cada proyecto lleva su propia versión y su `CHANGELOG.md`. Las etiquetas `v*` son del proyecto por capas y las `ddd-v*`, del
de Domain-Driven Design.

Los diseños y los planes de cada una están en [`docs/cys`](docs/cys).

## Licencia

[MIT](LICENSE)
