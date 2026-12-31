# Contextos

## Subdominios

Primero se divide el **problema** y se decide qué parte merece más esfuerzo.

| Subdominio | Tipo | Por qué |
|---|---|---|
| Proteger y mover el dinero | Principal | Un error aquí cuesta dinero. Tiene las reglas más difíciles |
| Conocer a los clientes | De soporte | Hace falta, pero no distingue a este banco |
| Emitir tarjetas | De soporte | Igual |

No hay ninguno genérico. La autenticación lo sería, y está fuera del proyecto.

## Qué es un contexto acotado

Es un límite dentro del cual cada palabra tiene **un solo significado** y existe un único modelo. La misma persona se ve distinta en cada
uno:

| Contexto | Cómo la llama | Qué le importa | Código |
|---|---|---|---|
| Clientes | Cliente | Documento, celular, correo y si está suspendida | [`Customer`](../src/main/java/com/example/bank/customers/domain/Customer.java) |
| Cuentas | Titular | Su id y su nombre | [`AccountHolder`](../src/main/java/com/example/bank/accounts/domain/AccountHolder.java) |
| Tarjetas | Nombre en la tarjeta | Solo el texto impreso | [`CardholderName`](../src/main/java/com/example/bank/cards/domain/CardholderName.java) |

**Cómo se reconoce un límite:** una palabra cambia de significado, las reglas son distintas o las partes cambian por motivos diferentes.

**Con qué no confundirlo:**

- No es un microservicio: aquí hay tres contextos en una sola aplicación.
- No es un subdominio: ese es una parte del problema, y el contexto, de la solución.
- No es solo una carpeta: si `cards` usara clases internas de `accounts`, no habría límite.

## Diagrama de contextos acotados

Cada recuadro es un límite, con su lenguaje, sus casos de uso y sus datos.

```mermaid
flowchart TB
    subgraph CL["Contexto Clientes · subdominio de soporte"]
        direction TB
        CL1["<b>Cliente</b><br/>documento, nombre, contacto, estado"]
        CL2["Registrar · Cambiar contacto<br/>Suspender · Reactivar"]
        CL3[("esquema customers")]
        CL1 ~~~ CL2 ~~~ CL3
    end
    subgraph CU["Contexto Cuentas · subdominio principal"]
        direction TB
        CU1["<b>Titular</b>: id y nombre<br/><b>Cuenta</b>: saldo, motivos, salida del día<br/><b>Movimiento</b>"]
        CU2["Abrir · Depositar · Retirar · Transferir<br/>Congelar · Descongelar · Cerrar"]
        CU3[("esquema accounts")]
        CU1 ~~~ CU2 ~~~ CU3
    end
    subgraph TA["Contexto Tarjetas · subdominio de soporte"]
        direction TB
        TA1["<b>Nombre en la tarjeta</b>: solo texto<br/><b>Tarjeta</b>: huella, vencimiento, motivos"]
        TA2["Emitir · Bloquear<br/>Desbloquear · Cancelar"]
        TA3[("esquema cards")]
        TA1 ~~~ TA2 ~~~ TA3
    end
```

Las transferencias están en Cuentas: separarlas partiría la protección del saldo. Ver [la decisión](decisiones/001-tres-contextos.md).

## Qué es un mapa de contextos

Un contexto define dónde vale un modelo. El **mapa de contextos** muestra todos los contextos y **cómo se relacionan**: quién depende de
quién, qué se intercambian y quién traduce.

**Cómo se lee:**

- ***Upstream* (proveedor):** sus cambios afectan al otro.
- ***Downstream* (consumidor):** recibe el efecto de esos cambios y decide cómo protegerse.
- La flecha indica influencia, no quién llama a quién.

**Qué no es.** No es un diagrama de despliegue, de clases ni de flujo de datos. Tampoco describe un ideal: muestra las relaciones que existen
de verdad, y se actualiza cuando cambian.

**Cómo se construye:**

1. Se listan los contextos.
2. Por cada par, se pregunta si uno necesita algo del otro. Si no, no hay línea.
3. Se decide quién es *upstream*: aquel cuyo cambio obliga al otro a adaptarse.
4. Se anota qué cruza el límite: eventos, consultas o datos.
5. Se elige el patrón de la relación.

## Patrones de relación

Son nueve, según el *Domain-Driven Design Reference* de Eric Evans:

| Patrón | Qué significa | En este banco |
|---|---|---|
| Asociación (*Partnership*) | Dos contextos se planifican juntos: si uno falla, fallan los dos | No |
| Núcleo compartido (*Shared Kernel*) | Comparten una parte pequeña del modelo, y cambiarla exige acuerdo | No: ningún concepto de negocio lo necesita |
| Cliente-proveedor (*Customer/Supplier*) | El proveedor tiene en cuenta lo que necesita el consumidor | **Sí**, en las dos relaciones |
| Conformista (*Conformist*) | El consumidor acepta el modelo del proveedor tal como es | No: Cuentas tiene su propio "titular" |
| Capa anticorrupción (*Anticorruption Layer*) | El consumidor traduce lo que recibe a su propio modelo | **Sí**, en Cuentas y en Tarjetas |
| Servicio abierto (*Open Host Service*) | El proveedor ofrece un acceso común para muchos consumidores | No: cada contexto tiene un solo consumidor |
| Lenguaje publicado (*Published Language*) | Un formato documentado para intercambiar información | **Sí**: los eventos y los `*Summary` |
| Caminos separados (*Separate Ways*) | No se integran, porque no compensa | Clientes y Tarjetas no tienen relación directa |
| Gran bola de lodo (*Big Ball of Mud*) | Una zona sin límites claros, que se aísla para que no contagie al resto | No |

"Cliente-proveedor" es el nombre del patrón y no se refiere a los clientes del banco.

## Mapa de contextos de este banco

```mermaid
flowchart LR
    CL["<b>Clientes</b><br/>soporte<br/><br/>Upstream<br/>Lenguaje publicado"]
    CU["<b>Cuentas</b><br/>principal<br/><br/>Downstream de Clientes: capa anticorrupción<br/>Upstream de Tarjetas: lenguaje publicado"]
    TA["<b>Tarjetas</b><br/>soporte<br/><br/>Downstream<br/>Capa anticorrupción"]
    CL -->|"Cliente-proveedor<br/>CustomerSuspended<br/>CustomerReactivated<br/>CustomerDirectory"| CU
    CU -->|"Cliente-proveedor<br/>AccountFrozen<br/>AccountUnfrozen<br/>AccountClosed<br/>AccountDirectory"| TA
```

La flecha va del proveedor al consumidor. **En el código, la dependencia va al revés:** Cuentas usa lo que publica Clientes, y Tarjetas, lo
que publica Cuentas.

| Relación | Qué se publica | Quién lo traduce |
|---|---|---|
| Clientes → Cuentas | [`CustomerSuspended`](../src/main/java/com/example/bank/customers/CustomerSuspended.java), [`CustomerReactivated`](../src/main/java/com/example/bank/customers/CustomerReactivated.java), [`CustomerDirectory`](../src/main/java/com/example/bank/customers/CustomerDirectory.java) | [`CustomerEventsListener`](../src/main/java/com/example/bank/accounts/infrastructure/CustomerEventsListener.java), [`CustomersTranslator`](../src/main/java/com/example/bank/accounts/infrastructure/CustomersTranslator.java) |
| Cuentas → Tarjetas | [`AccountFrozen`](../src/main/java/com/example/bank/accounts/AccountFrozen.java), [`AccountUnfrozen`](../src/main/java/com/example/bank/accounts/AccountUnfrozen.java), [`AccountClosed`](../src/main/java/com/example/bank/accounts/AccountClosed.java), [`AccountDirectory`](../src/main/java/com/example/bank/accounts/AccountDirectory.java) | [`AccountEventsListener`](../src/main/java/com/example/bank/cards/infrastructure/AccountEventsListener.java), [`AccountsTranslator`](../src/main/java/com/example/bank/cards/infrastructure/AccountsTranslator.java) |

**Ejemplo.** Clientes conoce documento, celular y correo. Cuentas solo necesita saber a nombre de quién está el dinero. Clientes publica un
[`CustomerSummary`](../src/main/java/com/example/bank/customers/CustomerSummary.java), y Cuentas lo convierte en un [`Applicant`](../src/main/java/com/example/bank/accounts/domain/Applicant.java), con el [`AccountHolder`](../src/main/java/com/example/bank/accounts/domain/AccountHolder.java) dentro. Si mañana Clientes separa los apellidos en dos campos, las reglas del dinero no
cambian.

## Cuándo se usa un evento y cuándo una consulta

- **Evento**, cuando el proveedor avisa de algo que ya pasó: "la cuenta se congeló".
- **Consulta** (`*Directory`), cuando el consumidor necesita una respuesta para decidir: "¿puede esta cuenta tener una tarjeta?".

Cada `*Directory` ofrece dos lecturas. La normal sirve para consultar. La otra, `findLocked`, además impide que el dato cambie hasta que termine la
operación. Es el acoplamiento más fuerte del diseño, y solo funciona porque hay una única base de datos.

## Cómo se entera Tarjetas de un congelamiento

1. Al recibir su primer motivo, [`Account`](../src/main/java/com/example/bank/accounts/domain/Account.java) anota el evento [`AccountFrozen`](../src/main/java/com/example/bank/accounts/AccountFrozen.java). Con los siguientes no anota nada, porque ya estaba congelada.
2. [`AccountService`](../src/main/java/com/example/bank/accounts/application/AccountService.java) guarda la cuenta y publica el evento.
3. [`AccountEventsListener`](../src/main/java/com/example/bank/cards/infrastructure/AccountEventsListener.java), en Tarjetas, lo recibe **en la misma transacción** y añade el motivo `ACCOUNT_FROZEN` a la tarjeta vigente.

Cuentas no sabe que Tarjetas existe. Y cuando la API responde "congelada", la tarjeta ya está bloqueada:
[`AccountEventsIT#theCardFollowsTheAccountWithoutLosingItsOwnBlock`](../src/test/java/com/example/bank/cards/infrastructure/AccountEventsIT.java).

## Quién vigila el mapa

| Test | Falla si… |
|---|---|
| [`ArchitectureTest#contextsRespectTheContextMap`](../src/test/java/com/example/bank/ArchitectureTest.java) | un contexto depende de otro que no está en el mapa, o de sus clases internas |
| [`ArchitectureTest#onlyTheAnticorruptionLayerKnowsOtherContexts`](../src/test/java/com/example/bank/ArchitectureTest.java) | alguien se salta la capa anticorrupción |
| [`ArchitectureTest#queriesOnlyNameTheirOwnTables`](../src/test/java/com/example/bank/ArchitectureTest.java) | una consulta nombra la tabla o la entidad de otro contexto |
| [`SchemaBoundariesIT#eachContextOnlyMapsItsOwnTables`](../src/test/java/com/example/bank/SchemaBoundariesIT.java) | una entidad usa el esquema de otro contexto |
| [`SchemaBoundariesIT#noForeignKeyCrossesContexts`](../src/test/java/com/example/bank/SchemaBoundariesIT.java) | una clave foránea une dos esquemas |
