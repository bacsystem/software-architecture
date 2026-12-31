# Conceptos de DDD

DDD es una forma de desarrollar software en la que **el modelo del negocio guía el código**. Lo describió Eric Evans en
*Domain-Driven Design* (2003). Tiene dos partes:

- **Diseño estratégico:** dividir el problema y poner límites. Se hace primero.
- **Diseño táctico:** construir el modelo dentro de cada límite.

```mermaid
flowchart TD
    D["Dominio: el problema"] --> S["Subdominios: partes del problema"]
    S --> C["Contextos acotados: límites de la solución"]
    L["Lenguaje ubicuo"] --- C
    C --> M["Mapa de contextos: relaciones"]
    C --> A["Agregados"]
    A --> E["Entidades"]
    A --> V["Objetos de valor"]
    A --> EV["Eventos de dominio"]
    A --- R["Repositorios"]
    SD["Servicios de dominio"] --> A
```

**Cuándo compensa.** Cuando las reglas son complejas, cambian a menudo y distintas áreas usan las mismas palabras con
significados diferentes. En aplicaciones que solo registran y consultan datos añade clases y capas sin beneficio.

El diseño estratégico es el que más aporta. Aplicar solo el táctico, con agregados y repositorios pero sin contextos ni lenguaje
común, es un error frecuente.

## Diseño estratégico

### Subdominio

**Qué problema resuelve.** No todas las partes del negocio merecen el mismo esfuerzo.

**Teoría.** Un subdominio es una parte del **problema**. Puede ser *principal* (lo que distingue al negocio), *de soporte* (necesario,
pero no distintivo) o *genérico* (igual en todas las empresas: se compra o se reutiliza).

**Cómo se representa.** Con una lista clasificada, o como etiqueta en el diagrama de contextos.

**En el código.** No es una clase: decide dónde se invierte. Cuentas es el principal y tiene el modelo más rico, [`Account`](../src/main/java/com/example/bank/accounts/domain/Account.java).
Clientes y Tarjetas son de soporte. Ver [los subdominios del banco](04-contextos.md#subdominios).

**Qué pasaría sin él.** Se dedicaría el mismo esfuerzo a registrar clientes que a proteger el dinero.

**Cuándo no usarlo.** Si el sistema hace una sola cosa, clasificarla no aporta nada.

### Contexto acotado

**Qué problema resuelve.** Una misma palabra significa cosas distintas según quién la use.

**Teoría.** Es el límite dentro del cual cada palabra tiene un solo significado y existe un único modelo (*bounded context*).
Pertenece a la **solución**, mientras que el subdominio pertenece al problema. Aquí coinciden uno a uno, pero no siempre es así.

**Cómo se representa.** Con un recuadro que contiene su lenguaje, sus casos de uso y sus datos. Ver
[el diagrama](04-contextos.md#diagrama-de-contextos-acotados).

**En el código.** Un paquete por contexto: `src/main/java/com/example/bank/customers`,
`src/main/java/com/example/bank/accounts` y `src/main/java/com/example/bank/cards`. [`ArchitectureTest`](../src/test/java/com/example/bank/ArchitectureTest.java) vigila los límites.

**Qué pasaría sin él.** Habría una sola clase `Cliente` para todos, y un cambio pedido por Tarjetas podría romper Cuentas.

**Cuándo no usarlo.** Con un modelo pequeño en el que cada palabra significa siempre lo mismo, basta con uno.

### Lenguaje ubicuo

**Qué problema resuelve.** El negocio dice una cosa, el código dice otra y alguien tiene que traducir.

**Teoría.** Son las mismas palabras en las conversaciones, los documentos y el código (*ubiquitous language*). Vale dentro de un
contexto; en otro, la palabra puede cambiar de significado.

**Cómo se representa.** Con un glosario por contexto. Ver [el del banco](03-lenguaje-ubicuo.md).

**En el código.** En los nombres: `freeze` en [`Account`](../src/main/java/com/example/bank/accounts/domain/Account.java) y `block` en [`Card`](../src/main/java/com/example/bank/cards/domain/Card.java), porque una cuenta se congela y una tarjeta se bloquea.
[`DocumentationTest#everyTermExistsInItsContext`](../src/test/java/com/example/bank/docs/DocumentationTest.java) comprueba que cada término del glosario exista.

**Qué pasaría sin él.** Un `setStatus(2)` que nadie del negocio reconoce, y errores al traducir.

**Cuándo no usarlo.** Siempre conviene. Lo que no hace falta es un glosario para palabras técnicas que el negocio no usa.

### Mapa de contextos

**Qué problema resuelve.** Las dependencias entre contextos existen aunque nadie las dibuje.

**Teoría.** Muestra todos los contextos y cómo se relacionan: quién depende de quién, qué se intercambian y quién traduce
(*context map*). El *upstream* es el proveedor, cuyos cambios afectan al otro; el *downstream* es el consumidor.

**Cómo se representa.** Con cajas y flechas del proveedor al consumidor, y el patrón de cada relación. Ver
[el mapa del banco](04-contextos.md#mapa-de-contextos-de-este-banco).

**En el código.** En el `package-info.java` de cada contexto, que declara de quién puede depender.
[`ArchitectureTest#contextsRespectTheContextMap`](../src/test/java/com/example/bank/ArchitectureTest.java) falla si el código no lo cumple.

**Qué pasaría sin él.** Las dependencias crecerían en cualquier dirección, hasta formar ciclos.

**Cuándo no usarlo.** Con un solo contexto no hay nada que relacionar.

### Lenguaje publicado

**Qué problema resuelve.** Un contexto necesita datos de otro sin conocer su modelo interno.

**Teoría.** Es un formato pequeño y documentado para intercambiar información (*published language*). Quien lo publica se compromete a
mantenerlo estable, y puede cambiar todo lo demás.

**Cómo se representa.** En el mapa, como los nombres escritos sobre la flecha.

**En el código.** Es lo único que hay en el paquete raíz de cada contexto: los eventos, como [`AccountFrozen`](../src/main/java/com/example/bank/accounts/AccountFrozen.java), y las consultas, como
[`AccountDirectory`](../src/main/java/com/example/bank/accounts/AccountDirectory.java), que devuelve un [`AccountSummary`](../src/main/java/com/example/bank/accounts/AccountSummary.java) sin saldo ni motivos.

**Qué pasaría sin él.** Tarjetas usaría [`Account`](../src/main/java/com/example/bank/accounts/domain/Account.java) directamente, y cualquier cambio en la cuenta podría romperla.

**Cuándo no usarlo.** Dentro de un mismo contexto: ahí se usa el modelo real.

### Capa anticorrupción

**Qué problema resuelve.** El modelo de otro contexto se cuela en el propio y lo deforma.

**Teoría.** Es una capa del consumidor que traduce lo que recibe a sus propias palabras (*anticorruption layer*). Si el proveedor cambia, solo cambia
la traducción.

**Cómo se representa.** En el mapa, como una etiqueta en el lado del consumidor.

**En el código.** En dos clases por contexto consumidor. [`CustomersTranslator`](../src/main/java/com/example/bank/accounts/infrastructure/CustomersTranslator.java) convierte un [`CustomerSummary`](../src/main/java/com/example/bank/customers/CustomerSummary.java) en un [`Applicant`](../src/main/java/com/example/bank/accounts/domain/Applicant.java), y
[`CustomerEventsListener`](../src/main/java/com/example/bank/accounts/infrastructure/CustomerEventsListener.java) convierte "cliente suspendido" en "congelar sus cuentas". En Tarjetas son [`AccountsTranslator`](../src/main/java/com/example/bank/cards/infrastructure/AccountsTranslator.java) y
[`AccountEventsListener`](../src/main/java/com/example/bank/cards/infrastructure/AccountEventsListener.java). Los casos de uso solo conocen las interfaces [`AccountHolders`](../src/main/java/com/example/bank/accounts/application/AccountHolders.java) y [`CardAccounts`](../src/main/java/com/example/bank/cards/application/CardAccounts.java). Traducir
no es decidir: el traductor dice que el solicitante está suspendido, y es [`Account`](../src/main/java/com/example/bank/accounts/domain/Account.java) quien se niega a abrir la cuenta.
[`ArchitectureTest#onlyTheAnticorruptionLayerKnowsOtherContexts`](../src/test/java/com/example/bank/ArchitectureTest.java) impide que otra clase use lo que publica otro contexto.

**Qué pasaría sin él.** Las reglas del dinero hablarían de documentos y celulares, y cambiarían con ellos.

**Cuándo no usarlo.** Si el modelo del proveedor ya encaja con el tuyo, traducirlo es trabajo repetido: basta con ser conformista.

## Diseño táctico

### Entidad

**Qué problema resuelve.** Algunas cosas siguen siendo las mismas aunque cambien todos sus datos.

**Teoría.** Tiene identidad. Dos entidades son la misma si tienen el mismo id, no si tienen los mismos datos.

**Cómo se representa.** Como una clase con id en el diagrama de clases.

**En el código.** [`Account`](../src/main/java/com/example/bank/accounts/domain/Account.java), [`Customer`](../src/main/java/com/example/bank/customers/domain/Customer.java), [`Card`](../src/main/java/com/example/bank/cards/domain/Card.java) y [`Movement`](../src/main/java/com/example/bank/accounts/domain/Movement.java). Cada una tiene su propio tipo de id, como [`AccountId`](../src/main/java/com/example/bank/accounts/domain/AccountId.java), para no poder
confundirlos. No tienen `set`: cambian con operaciones del negocio, como `withdraw` o `suspend`.

**Qué pasaría sin él.** Dos cuentas vacías en la misma moneda parecerían la misma cuenta.

**Cuándo no usarlo.** Si nadie pregunta "¿cuál de ellas?", es un objeto de valor.

### Objeto de valor

**Qué problema resuelve.** Los números y textos sueltos no dicen qué son ni si son válidos.

**Teoría.** Se define por su valor, no cambia y siempre es válido (*value object*). Para modificarlo se crea otro.

**Cómo se representa.** Como un atributo del agregado, con su tipo.

**En el código.** Son `record`. [`Money`](../src/main/java/com/example/bank/accounts/domain/Money.java) une importe y moneda, y se niega a sumar soles con dólares. [`DailyOutflow`](../src/main/java/com/example/bank/accounts/domain/DailyOutflow.java) guarda el uso del día.
[`IdentityDocument`](../src/main/java/com/example/bank/customers/domain/IdentityDocument.java) no se puede crear con un DNI de siete cifras. Los tests: [`MoneyTest`](../src/test/java/com/example/bank/accounts/domain/MoneyTest.java) y [`CustomerValuesTest`](../src/test/java/com/example/bank/customers/domain/CustomerValuesTest.java).

**Qué pasaría sin él.** Habría importes sin moneda, y la misma validación repetida en muchos sitios.

**Cuándo no usarlo.** Si el dato no tiene reglas ni operaciones, un tipo de Java basta: los 4 últimos dígitos de la tarjeta son un `String`.

### Agregado

**Qué problema resuelve.** Hay reglas que afectan a varios datos a la vez y deben cumplirse siempre.

**Teoría.** Es un grupo de objetos que se carga, se modifica y se guarda como una unidad. Marca hasta dónde llega la consistencia
inmediata. Se diseña pequeño: solo lo que sus reglas necesitan.

**Cómo se representa.** Como un recuadro en el diagrama de clases, con su raíz señalada. Ver [el modelo](05-modelo-tactico.md#modelo).

**En el código.** Cuatro: [`Customer`](../src/main/java/com/example/bank/customers/domain/Customer.java), [`Account`](../src/main/java/com/example/bank/accounts/domain/Account.java), [`Movement`](../src/main/java/com/example/bank/accounts/domain/Movement.java) y [`Card`](../src/main/java/com/example/bank/cards/domain/Card.java). El de la cuenta contiene saldo, motivos de congelamiento y salida
del día, porque las reglas los comparan entre sí. No contiene los movimientos, porque ninguna regla los lee.

**Qué pasaría sin él.** Dos partes del código cambiarían el saldo y el uso del día por separado, y dejarían de cuadrar.

**Cuándo no usarlo.** Para listados e informes: se consulta directamente, sin cargar agregados para cada pantalla.

### Raíz de agregado

**Qué problema resuelve.** Si cualquiera puede tocar las partes del agregado, nadie garantiza sus reglas.

**Teoría.** Es la entidad por la que se entra al agregado (*aggregate root*), la única que se puede usar desde fuera. Los demás agregados
la nombran solo por su id.

**Cómo se representa.** Con el estereotipo `<<raíz>>`.

**En el código.** Todas menos el movimiento, que nunca cambia, heredan de [`AggregateRoot`](../src/main/java/com/example/bank/shared/AggregateRoot.java), donde anotan sus eventos. Para cambiar el saldo solo se puede llamar a `deposit`,
`withdraw` o al servicio de transferencia; no hay `setBalance`. [`Card`](../src/main/java/com/example/bank/cards/domain/Card.java) guarda el id de la cuenta, no la cuenta.

**Qué pasaría sin él.** Un controlador podría restar el saldo sin mirar el límite diario.

**Cuándo no usarlo.** Va siempre con el agregado. Si el agregado es un solo objeto, él mismo es la raíz.

### Invariante

**Qué problema resuelve.** Hay que saber qué reglas no se pueden romper nunca, ni por un momento.

**Teoría.** Es una condición que se cumple siempre al terminar una operación. Las que afectan a un agregado las protege su raíz.

**Cómo se representa.** Con una tabla: regla, responsable y prueba. Ver [las del banco](05-modelo-tactico.md#invariantes).

**En el código.** [`Account`](../src/main/java/com/example/bank/accounts/domain/Account.java) comprueba todo antes de cambiar nada. La base repite las más graves con `CHECK`, como última defensa, en
`src/main/resources/db/migration/V2__create_accounts.sql`.

**Qué pasaría sin él.** Las reglas se comprobarían unas veces sí y otras no, y habría saldos negativos.

**Cuándo no usarlo.** Una validación de formato, como la forma de un correo, no es una invariante del negocio.

### Evento de dominio

**Qué problema resuelve.** Algo que pasa en un contexto interesa a otro, y el primero no debería conocerlo.

**Teoría.** Es un hecho del negocio que ya ocurrió. Se nombra en pasado y no se puede cambiar (*domain event*).

**Cómo se representa.** Como un mensaje en un diagrama de secuencia, y sobre la flecha del mapa.

**En el código.** El agregado lo anota al cambiar; [`DomainEvents`](../src/main/java/com/example/bank/shared/spring/DomainEvents.java) lo publica después de guardar. Son cinco: [`CustomerSuspended`](../src/main/java/com/example/bank/customers/CustomerSuspended.java),
[`CustomerReactivated`](../src/main/java/com/example/bank/customers/CustomerReactivated.java), [`AccountFrozen`](../src/main/java/com/example/bank/accounts/AccountFrozen.java), [`AccountUnfrozen`](../src/main/java/com/example/bank/accounts/AccountUnfrozen.java) y [`AccountClosed`](../src/main/java/com/example/bank/accounts/AccountClosed.java). Llevan solo el id y la hora, sin datos
personales. Ver [por qué son síncronos](decisiones/005-eventos-sincronos.md).

**Qué pasaría sin él.** Cuentas llamaría a Tarjetas, Tarjetas a Cuentas, y habría un ciclo.

**Cuándo no usarlo.** Si nadie lo escucha. Un depósito no publica nada, porque a nadie más le interesa.

### Repositorio

**Qué problema resuelve.** Las reglas del negocio acaban mezcladas con SQL.

**Teoría.** Se comporta como una colección de agregados: se piden y se guardan enteros, sin mostrar cómo (*repository*). Hay uno por agregado, no uno
por tabla.

**Cómo se representa.** Como una interfaz junto al agregado.

**En el código.** La interfaz es del dominio, [`AccountRepository`](../src/main/java/com/example/bank/accounts/domain/AccountRepository.java), y la implementación es de infraestructura, [`JpaAccountRepository`](../src/main/java/com/example/bank/accounts/infrastructure/JpaAccountRepository.java).
[`AccountEntity`](../src/main/java/com/example/bank/accounts/infrastructure/AccountEntity.java) es la fila de la tabla y se convierte en [`Account`](../src/main/java/com/example/bank/accounts/domain/Account.java).

**Qué pasaría sin él.** Cambiar una tabla obligaría a tocar las reglas, y probarlas exigiría una base de datos.

**Cuándo no usarlo.** Para consultas complejas de solo lectura, una consulta directa es más clara.

### Servicio de dominio

**Qué problema resuelve.** Hay reglas que no pertenecen a ninguna entidad.

**Teoría.** Es una operación del negocio, sin estado, que afecta a varios agregados o no encaja en uno solo (*domain service*). Usa el lenguaje del negocio
y no sabe de transacciones ni de bases de datos.

**Cómo se representa.** Con el estereotipo `<<servicio>>`.

**En el código.** [`FundsTransfer`](../src/main/java/com/example/bank/accounts/domain/FundsTransfer.java). Transferir afecta a dos cuentas iguales en importancia: si estuviera en la de origen, tendría que
modificar otra raíz, y una cuenta solo debe proteger lo suyo. El servicio comprueba lo que depende de las dos (que sean
distintas y de la misma moneda) y cada [`Account`](../src/main/java/com/example/bank/accounts/domain/Account.java) hace su parte. [`DailyLimitPolicy`](../src/main/java/com/example/bank/accounts/domain/DailyLimitPolicy.java) es otro caso: una política que se
puede cambiar sin tocar la cuenta.

**Qué pasaría sin él.** La regla acabaría en una de las cuentas o en el servicio de aplicación.

**Cuándo no usarlo.** Si la regla cabe en una entidad. Con demasiados servicios, las entidades se quedan en simples datos: es el *modelo
anémico*.

### Servicio de aplicación

**Qué problema resuelve.** Alguien tiene que abrir la transacción, cargar, guardar y publicar.

**Teoría.** Coordina un caso de uso y no toma decisiones de negocio (*application service*). Es la puerta de entrada al modelo.

**Cómo se representa.** Como un participante del diagrama de secuencia, entre la API y el dominio.

**En el código.** [`CustomerService`](../src/main/java/com/example/bank/customers/application/CustomerService.java), [`AccountService`](../src/main/java/com/example/bank/accounts/application/AccountService.java), [`MoneyService`](../src/main/java/com/example/bank/accounts/application/MoneyService.java) y [`CardService`](../src/main/java/com/example/bank/cards/application/CardService.java). Casi todos sus métodos siguen los mismos pasos:
bloquear, pedir la hora, llamar al agregado, guardar y publicar.

**Qué pasaría sin él.** Los controladores manejarían transacciones, y las reglas se repetirían en cada uno.

**Cuándo no usarlo.** Si contiene un `if` del negocio, probablemente esa línea va en el dominio. [`CardService`](../src/main/java/com/example/bank/cards/application/CardService.java) tiene uno, "ya hay una
tarjeta vigente", porque es una regla sobre todas las tarjetas de la cuenta, y una sola no puede responderla.

## Otros patrones

La **fábrica** (*factory*) crea agregados válidos. Aquí basta con métodos: `Account.open`, `Customer.register` y `Card.issue` crean y rechazan lo que no
se puede crear, y `restore` reconstruye lo ya guardado. Una clase aparte solo compensa cuando crear es complicado.

## Patrones que no se aplican

| Patrón | Qué es | Por qué aquí no |
|---|---|---|
| CQRS | Un modelo para escribir y otro para leer | Las consultas son simples y salen del mismo modelo. Tendrá su propia arquitectura |
| *Event sourcing* | Guardar los eventos y calcular el estado a partir de ellos | Con el saldo y su historial es suficiente |
| Saga | Una operación en varios pasos, que se deshacen si uno falla | Todo ocurre en una base, y una transacción ya lo garantiza |
| *Outbox* | Guardar los eventos junto a los datos para enviarlos después | Los eventos no salen del proceso, y no se pueden perder |
| Núcleo compartido | Una parte del modelo común a varios contextos | Ningún concepto lo necesita: `Money` solo se usa en Cuentas. `shared` es técnico, no del negocio |
