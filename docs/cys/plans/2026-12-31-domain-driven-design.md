# Domain-Driven Design Implementation Plan

> **For agentic workers:** execute this plan with /cys:run-plan, which
> recommends light mode (cys:light) or the parallel-plan-executor Workflow.
> Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Reimplementar el banco con Domain-Driven Design en `domain-driven-design/`, con su teoría documentada y sus límites comprobados por tests, y conservar el proyecto actual en `layered-architecture/`.

**Architecture:** Un proyecto Maven con un paquete por contexto (`customers`, `accounts`, `cards`) y capas `web`, `application`, `domain` e `infrastructure` dentro de cada uno. El dominio es Java puro. Los contextos se comunican con eventos síncronos y una consulta publicada, en una sola transacción.

**Tech Stack:** Java 21, Spring Boot 4.2.1, Maven, PostgreSQL 18, Flyway, springdoc 3.3.1, Spring Modulith 2.2.0 (`api` y `starter-test`), JUnit, MockMvc, Testcontainers.

**Spec:** `docs/cys/specs/2026-12-31-domain-driven-design-design.md`

## Global Constraints

- El spec manda. Sus secciones 3 (reglas), 6 (modelo), 7 (eventos), 8 (concurrencia), 10 (tablas) y 11 (API) se leen antes de cada tarea.
- Java `release` 21; Maven Enforcer comprueba el JDK, como en el `pom.xml` actual. No se añaden más dependencias que las del Tech Stack, ni los starters de eventos de Modulith.
- El código de `layered-architecture` se copia y se adapta. Ningún proyecto depende del otro para compilar, probarse o ejecutarse.
- Paquete base `com.example.bank`. `domain` usa solo Java, el paquete raíz de `shared` y los eventos del paquete raíz de su propio contexto. `application` no depende de `web` ni de `infrastructure`.
- Dependencias entre contextos: `customers` → `shared`; `accounts` → `customers`, `shared`; `cards` → `accounts`, `shared`. Solo se usa el paquete raíz del otro contexto.
- En una operación de escritura, la primera lectura de un agregado existente ya lo bloquea. Orden: cliente → cuentas → tarjetas. Varias cuentas se bloquean con `ORDER BY id` en la base; nunca se ordena con `UUID.compareTo`.
- Eventos con `ApplicationEventPublisher` y `@EventListener`. Nunca `@TransactionalEventListener` ni `@ApplicationModuleListener`.
- La hora se pide después de bloquear, truncada a microsegundos. Límite diario: 5000.00 PEN y 1500.00 USD, día en `America/Lima`. Vencimiento de tarjetas en UTC.
- `lock_timeout` de 5 s y pool de 10, configurables. API en 8081 (`SERVER_PORT`). Mismo servidor PostgreSQL que el proyecto por capas (`DB_PORT`, 5432 por defecto) y base propia, `bank_ddd`. Compose `bank-ddd`, solo para quien no tenga servidor.
- Todo campo simple de un DTO lleva `@Schema(example = "…")`, salvo fechas e identificadores: la colección de Postman sale de ahí.
- Los bloqueos se toman con JPA, no con `JdbcTemplate`: solo así un bloqueo agotado llega como `PessimisticLockingFailureException` y responde `503`.
- Errores `application/problem+json` con `code`. Repetir una acción de estado responde `200` sin cambios.
- Documento, celular, correo y número de tarjeta completos no aparecen en respuestas, `toString()`, errores ni logs, salvo el número en la respuesta de emisión. Las respuestas con datos del cliente o el número completo llevan `Cache-Control: no-store`.
- Tests `*Test`: sin Docker, con `./mvnw test`. Tests `*IT`: Testcontainers, con `./mvnw verify`. Si Docker no responde, la tarea se reporta como BLOCKED; no se sustituye PostgreSQL.
- No detener ni borrar contenedores, volúmenes ni procesos ajenos. En este equipo el servidor compartido es `bank-account-api-postgres-1`, en el puerto 55432: se le añade la base `bank_ddd` y no se detiene, no se borra y no se escribe en su base `bank`. `postgres-dev` (5432) es de otros proyectos y no se usa.
- El plan fija firmas, reglas y tests; el cuerpo lo escribe quien implementa. Si una indicación contiene un defecto, se corrige y se explica en el informe, sin debilitar los tests.
- Código en inglés; mensajes al usuario, comentarios y documentación en español. Commits en inglés, Conventional Commits. Solo datos ficticios.

## Dependencias

```text
1 mover → 2 base ─┬→ 3 Clientes ───────┬→ 5 Cuentas completa → 6 Tarjetas → 7 carreras → 8 Postman → 9 documentación
                  └→ 4 dominio Cuentas ┘
```

Solo la 3 y la 4 pueden ir a la vez. La 8 espera a la 7, porque una corrección de la API cambiaría la colección.

En las listas de archivos, los paquetes van completos. Los DTO y clases auxiliares `package-private` que necesite cada paquete se añaden dentro de los directorios de la tarea.

---

### Task 1: Mover el proyecto actual a layered-architecture

**Files:**
- Create: `layered-architecture/pom.xml`
- Create: `layered-architecture/README.md`
- Modify: `README.md`

**Interfaces:**
- Consumes: None
- Produces: `layered-architecture/pom.xml`

- [ ] **Step 1: Comprobar el punto de partida.** `./mvnw -q verify` en la raíz. Esperado: código de salida 0. Si ya falla, detenerse e informar.
- [ ] **Step 2: Mover sin editar nada.**

```bash
mkdir layered-architecture
git mv src pom.xml mvnw mvnw.cmd .mvn compose.yaml postman README.md CHANGELOG.md layered-architecture/
git commit -m "refactor: move the layered project to its own directory"
```

`.gitignore` y `docs/` se quedan en la raíz. `target/` de la raíz está ignorado: no se mueve ni se borra.

- [ ] **Step 3: Comprobar el resultado.** Esperado: código de salida 0, y el historial muestra commits anteriores al movimiento.

```bash
(cd layered-architecture && ./mvnw -q verify)
git log --follow --oneline -- layered-architecture/src/main/java/com/example/bankaccount/domain/Account.java | wc -l   # más de 1
```

- [ ] **Step 4: README.** El de la raíz, nuevo: título, una frase sobre el objetivo (el mismo banco en varias arquitecturas, para aprender y comparar) y una tabla `Arquitectura | Carpeta | Documentación | Colección de Postman` con la fila de capas. No nombra las que no existen. En `layered-architecture/README.md` se añade al inicio que los comandos se ejecutan dentro de esa carpeta.
- [ ] **Step 5: Commit.** `git add README.md layered-architecture/README.md && git commit -m "docs: add the architecture index"`

---

### Task 2: Base del proyecto DDD

**Files:**
- Create: `domain-driven-design/pom.xml`
- Create: `domain-driven-design/mvnw`
- Create: `domain-driven-design/mvnw.cmd`
- Create: `domain-driven-design/.mvn/wrapper/maven-wrapper.properties`
- Create: `domain-driven-design/compose.yaml`
- Create: `domain-driven-design/src/main/resources/application.yaml`
- Create: `domain-driven-design/src/main/java/com/example/bank/BankApplication.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/shared/package-info.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/shared/AggregateRoot.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/shared/BusinessRule.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/shared/BusinessRuleException.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/shared/NotFoundException.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/shared/spring/SystemTime.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/shared/spring/DomainEvents.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/shared/web/ApiErrors.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/shared/web/OpenApiErrors.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/shared/web/ApiExceptionHandler.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/shared/web/MalformedJsonModule.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/shared/web/TextOnlyDeserializer.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/ArchitectureTest.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/ApplicationIT.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/shared/AggregateRootTest.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/shared/spring/SystemTimeTest.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/shared/web/ApiExceptionHandlerTest.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/support/IntegrationTest.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/support/PostgresContainerConfig.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/support/MutableClock.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/support/Concurrently.java`

**Interfaces:**
- Consumes: `layered-architecture/pom.xml`
- Produces: `AggregateRoot`
- Produces: `BusinessRule`
- Produces: `BusinessRuleException`
- Produces: `NotFoundException`
- Produces: `SystemTime`
- Produces: `DomainEvents`
- Produces: `ApiErrors`
- Produces: `TextOnlyDeserializer`
- Produces: `IntegrationTest`
- Produces: `MutableClock`
- Produces: `Concurrently`

- [ ] **Step 1: Proyecto.** Copiar wrapper, `pom.xml` y `compose.yaml` de `layered-architecture`. Cambios:
  - `pom.xml`: `artifactId` `bank-ddd`, versión `0.1.0-SNAPSHOT`, BOM `org.springframework.modulith:spring-modulith-bom:2.2.0`, `spring-modulith-api` y `spring-modulith-starter-test` (`test`).
  - `compose.yaml`: `name: bank-ddd` y `POSTGRES_DB: bank_ddd`. El puerto no cambia.
  - `application.yaml`: el actual, con nombre `bank-ddd`, base `bank_ddd` en la URL, `server.port: ${SERVER_PORT:8081}`, `maximum-pool-size: ${DB_POOL_SIZE:10}` y, en `data-source-properties`, `options: -c lock_timeout=${DB_LOCK_TIMEOUT_MS:5000}`. Se conserva `logServerErrorDetail: false`.
- [ ] **Step 2: Soporte de tests.**
  - `MutableClock extends Clock`: por defecto da la hora del sistema; `setTo(Instant)` la fija y `reset()` la suelta. `IntegrationTest` lo registra como `@Primary` y lo suelta después de cada test.
  - Las clases de ayuda que necesitan servicios son `@Component` en `com.example.bank.support`, que entra en el escaneo.
  - `Concurrently.run(List<Callable<T>>)`: el `runTogether` de `MoneyServiceIT`, con su límite de 30 s.
- [ ] **Step 3: Tests que fallan.**

```java
class AggregateRootTest {
    private static final class Sample extends AggregateRoot {
        void happen(String event) { register(event); }
    }

    @Test
    void handsOverEachEventOnceAndInOrder() {
        Sample sample = new Sample();
        sample.happen("uno");
        sample.happen("dos");

        assertThat(sample.pullEvents()).containsExactly("uno", "dos");
        assertThat(sample.pullEvents()).isEmpty();
    }
}
```

```java
class ArchitectureTest {
    private static final JavaClasses CLASSES = new ClassFileImporter()
            .withImportOption(new ImportOption.DoNotIncludeTests()).importPackages("com.example.bank");

    @Test
    void contextsRespectTheContextMap() {
        ApplicationModules.of(BankApplication.class).verify();
    }

    @Test
    void theDomainIsPlainJava() {
        noClasses().that().resideInAPackage("..domain..")
                .should().dependOnClassesThat().resideInAnyPackage("org.springframework..", "jakarta..",
                        "org.hibernate..", "tools.jackson..", "..application..", "..infrastructure..", "..web..",
                        "..shared.spring..")
                .allowEmptyShould(true).check(CLASSES);
    }

    @Test
    void useCasesDoNotKnowTheOuterLayers() {
        noClasses().that().resideInAPackage("..application..")
                .should().dependOnClassesThat().resideInAnyPackage("..infrastructure..", "..web..", "jakarta.persistence..")
                .allowEmptyShould(true).check(CLASSES);
    }
}
```

  `ApplicationIT` arranca el contexto **sin** `MutableClock`, como en producción, y comprueba que `show lock_timeout` devuelve `5s`. `SystemTimeTest` copia `DatabaseTimeTest`. `ApiExceptionHandlerTest` copia el actual usando un controlador propio del test, y añade: `NotFoundException("X_NOT_FOUND", …)` → `404`; `BusinessRuleException` → `422`; `PessimisticLockingFailureException` y sus subclases → `503 TEMPORARILY_UNAVAILABLE`; cualquier otra → `500 INTERNAL_ERROR` sin su mensaje.

- [ ] **Step 4: Ejecutar.** `cd domain-driven-design && ./mvnw -q test`. Esperado: error de compilación, faltan las clases de `shared`.
- [ ] **Step 5: Implementar.**

```java
public abstract class AggregateRoot {
    protected final void register(Object event);
    public final List<Object> pullEvents();   // los entrega y los olvida
}
public interface BusinessRule { String name(); String message(); }
public class BusinessRuleException extends RuntimeException { public BusinessRuleException(BusinessRule rule); public BusinessRule rule(); }
public class NotFoundException extends RuntimeException { public NotFoundException(String code, String message); public String code(); }
@Component public class SystemTime { public Instant now(); }                         // Clock inyectado, a microsegundos
@Component public class DomainEvents { public void publish(AggregateRoot aggregate); } // publica pullEvents() en orden
public @interface ApiErrors { String[] notFound() default {}; String[] rules() default {}; boolean locks() default false; }
```

  - `BankApplication` declara `@Bean Clock` con `Clock.systemUTC()`.
  - `OpenApiErrors` documenta siempre `400 VALIDATION_ERROR`; `notFound` como `404`, `rules` como `422` y `locks` como `503 TEMPORARILY_UNAVAILABLE`. Así `shared` no conoce los códigos de los contextos.
  - `shared/package-info.java`: `@ApplicationModule(type = OPEN, allowedDependencies = {})`.
- [ ] **Step 6: Comprobar que los tests de límites detectan un cruce.** Crear temporalmente una clase en `com.example.bank.a.domain` y otra en `com.example.bank.b` que la use; `contextsRespectTheContextMap` debe fallar. Añadir un import de Spring a la primera; `theDomainIsPlainJava` debe fallar. Borrar ambas y pegar los dos errores en el informe.
- [ ] **Step 7: Verificar.** `./mvnw -q verify`. Esperado: código de salida 0.
- [ ] **Step 8: Commit.** `git add domain-driven-design && git commit -m "feat(ddd): add the project base and architecture tests"`

---

### Task 3: Contexto Clientes

**Files:**
- Create: `domain-driven-design/src/main/resources/db/migration/V1__create_customers.sql`
- Create: `domain-driven-design/src/main/java/com/example/bank/customers/package-info.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/customers/CustomerSuspended.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/customers/CustomerReactivated.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/customers/CustomerSummary.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/customers/CustomerDirectory.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/customers/domain/Customer.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/customers/domain/CustomerId.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/customers/domain/CustomerStatus.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/customers/domain/CustomerRule.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/customers/domain/CustomerRepository.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/customers/domain/DocumentType.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/customers/domain/IdentityDocument.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/customers/domain/FullName.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/customers/domain/PhoneNumber.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/customers/domain/EmailAddress.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/customers/domain/ContactDetails.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/customers/application/CustomerService.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/customers/infrastructure/CustomerEntity.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/customers/infrastructure/JpaCustomerRepository.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/customers/infrastructure/JpaCustomerDirectory.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/customers/web/CustomerController.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/support/TestCustomers.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/customers/domain/CustomerTest.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/customers/domain/CustomerValuesTest.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/customers/application/CustomerServiceIT.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/customers/infrastructure/CustomerPersistenceIT.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/customers/web/CustomerControllerTest.java`

**Interfaces:**
- Consumes: `AggregateRoot`
- Consumes: `BusinessRule`
- Consumes: `NotFoundException`
- Consumes: `SystemTime`
- Consumes: `DomainEvents`
- Consumes: `ApiErrors`
- Consumes: `IntegrationTest`
- Consumes: `Concurrently`
- Produces: `CustomerSuspended`
- Produces: `CustomerReactivated`
- Produces: `CustomerSummary`
- Produces: `CustomerDirectory`
- Produces: `CustomerService`
- Produces: `TestCustomers`

- [ ] **Step 1: Tests de dominio que fallan.**

```java
class CustomerTest {
    private static final Instant NOW = Instant.parse("2026-12-31T15:00:00Z");

    @Test
    void startsActiveWithoutEvents() {
        Customer customer = ana();
        assertThat(customer.status()).isEqualTo(CustomerStatus.ACTIVE);
        assertThat(customer.pullEvents()).isEmpty();
    }

    @Test
    void suspendingTwicePublishesOnce() {
        Customer customer = ana();
        customer.suspend(NOW);
        customer.suspend(NOW.plusSeconds(1));
        assertThat(customer.status()).isEqualTo(CustomerStatus.SUSPENDED);
        assertThat(customer.pullEvents()).containsExactly(new CustomerSuspended(customer.id().value(), NOW));
    }

    @Test
    void reactivatingPublishesOnlyWhenSuspended() {
        Customer customer = ana();
        customer.reactivate(NOW);
        assertThat(customer.pullEvents()).isEmpty();

        customer.suspend(NOW);
        customer.pullEvents();
        customer.reactivate(NOW);
        assertThat(customer.status()).isEqualTo(CustomerStatus.ACTIVE);
        assertThat(customer.pullEvents()).containsExactly(new CustomerReactivated(customer.id().value(), NOW));
    }

    @Test
    void aSuspendedCustomerCanChangeTheContact() {
        Customer customer = ana();
        customer.suspend(NOW);
        customer.changeContact(new ContactDetails(new PhoneNumber("+51911222333"), new EmailAddress("ana.nueva@example.com")));
        assertThat(customer.contact().phone().value()).isEqualTo("+51911222333");
        assertThat(customer.status()).isEqualTo(CustomerStatus.SUSPENDED);
    }

    @Test
    void neverPrintsPersonalData() {
        assertThat(ana().toString() + ana().document() + ana().contact() + ana().name())
                .doesNotContain("00000001", "987654321", "ana@example.com");
    }

    private static Customer ana() {
        return Customer.register(new IdentityDocument(DocumentType.DNI, "00000001"), new FullName("Ana", "Pérez"),
                new ContactDetails(new PhoneNumber("+51987654321"), new EmailAddress("ana@example.com")), NOW);
    }
}
```

  `CustomerValuesTest` adapta todos los casos de `PersonalDataTest` y añade que cada constructor rechaza con `IllegalArgumentException`, sin mostrar el valor: `DNI` `1234567`, `CE` `12345678`, `PASSPORT` `AB123`, celular `+51887654321` y un nombre en blanco.

- [ ] **Step 2: Ejecutar.** `./mvnw -q test -Dtest='Customer*Test'`. Esperado: no compila.
- [ ] **Step 3: Dominio.**

```java
// paquete raíz: lo único que ven los demás contextos
public record CustomerSuspended(UUID customerId, Instant occurredAt) {}
public record CustomerReactivated(UUID customerId, Instant occurredAt) {}
public record CustomerSummary(UUID id, String fullName, boolean active) {}
public interface CustomerDirectory {
    Optional<CustomerSummary> find(UUID customerId);
    Optional<CustomerSummary> findLocked(UUID customerId);  // FOR SHARE hasta el final de la transacción
}

// domain
public final class Customer extends AggregateRoot {
    public static Customer register(IdentityDocument document, FullName name, ContactDetails contact, Instant at);
    public static Customer restore(CustomerId id, IdentityDocument document, FullName name, ContactDetails contact, CustomerStatus status, Instant createdAt);
    public void suspend(Instant at);
    public void reactivate(Instant at);
    public void changeContact(ContactDetails contact);
}
public interface CustomerRepository {
    boolean add(Customer customer);              // false si el documento ya existe
    Optional<Customer> find(CustomerId id);
    Optional<Customer> lock(CustomerId id);      // FOR UPDATE
    void save(Customer customer);
}
```

  `CustomerRule`: `CUSTOMER_ALREADY_EXISTS`, "Ya existe un cliente con ese documento". La normalización y el enmascarado de `PersonalData` pasan a métodos de cada objeto de valor (`IdentityDocument.normalize`, `masked()`, etc.). La petición normaliza antes de validar, como ahora.

- [ ] **Step 4: Tests de integración y web que fallan.** `TestCustomers` es un `@Component` con `nextDni()`, `json(...)` y `UUID register()`. Se adaptan `CustomerServiceIT`, `CustomerControllerTest` y `CustomerSchemaIT` (en `CustomerPersistenceIT`), y se añade:

| Test | Comprueba |
|---|---|
| `keepsEveryFieldInARoundTrip` | Un cliente suspendido y con contacto cambiado se lee igual que se guardó |
| `rejectsAnUnknownStatus` | El `CHECK` de `status` rechaza `OTHER` |
| `suspendsAndReactivates` | `status` guardado y un evento por cambio (`@RecordApplicationEvents`) |
| `createsOnlyOneCustomerFromSimultaneousRequests` | Diez altas; se repite con `DNI`, `CE` y `PASSPORT` |
| `theDirectoryNeedsATransactionToLock` | `findLocked` sin transacción lanza `IllegalTransactionStateException` |
| `suspendAnswersWithTheStatus` | `POST /customers/{id}/suspend` y `/reactivate`: `200`, `status`, `no-store`; id desconocido `404`; id mal formado `400` |

- [ ] **Step 5: Implementar el resto.**

```java
@Service public class CustomerService {
    public Customer register(IdentityDocument document, FullName name, ContactDetails contact);
    public Customer get(UUID customerId);
    public Customer changeContact(UUID customerId, ContactDetails contact);  // bloquea antes de leer
    public Customer suspend(UUID customerId);
    public Customer reactivate(UUID customerId);
}
```

  - Tabla `customers.customer` según la sección 10; `package-info`: `@ApplicationModule(allowedDependencies = "shared")`.
  - `findLocked` con `PESSIMISTIC_READ` y `Propagation.MANDATORY`. `add` conserva el `ON CONFLICT DO NOTHING`.
  - Cada escritura: bloquear, pedir la hora, cambiar, `save` y `events.publish(customer)`.
  - `GET /customers/{id}/accounts` no va aquí: es de Cuentas.
- [ ] **Step 6: Verificar.** `./mvnw -q verify`. Esperado: código de salida 0, incluido `ArchitectureTest`.
- [ ] **Step 7: Commit.** `git add domain-driven-design && git commit -m "feat(ddd): add the customers context"`

---

### Task 4: Dominio de Cuentas

**Files:**
- Create: `domain-driven-design/src/main/java/com/example/bank/accounts/AccountFrozen.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/accounts/AccountUnfrozen.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/accounts/AccountClosed.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/accounts/domain/Account.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/accounts/domain/AccountId.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/accounts/domain/AccountNumber.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/accounts/domain/AccountHolder.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/accounts/domain/AccountStatus.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/accounts/domain/AccountRule.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/accounts/domain/FreezeReason.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/accounts/domain/Currency.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/accounts/domain/Money.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/accounts/domain/DailyOutflow.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/accounts/domain/DailyLimitPolicy.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/accounts/domain/Movement.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/accounts/domain/MovementType.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/accounts/domain/FundsTransfer.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/accounts/domain/AccountRepository.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/accounts/domain/MovementRepository.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/accounts/domain/MoneyTest.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/accounts/domain/AccountTest.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/accounts/domain/AccountStatusTest.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/accounts/domain/DailyLimitTest.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/accounts/domain/FundsTransferTest.java`

**Interfaces:**
- Consumes: `AggregateRoot`
- Consumes: `BusinessRule`
- Consumes: `BusinessRuleException`
- Produces: `AccountFrozen`
- Produces: `AccountUnfrozen`
- Produces: `AccountClosed`
- Produces: `Account`
- Produces: `AccountId`
- Produces: `AccountHolder`
- Produces: `AccountRule`
- Produces: `FreezeReason`
- Produces: `Currency`
- Produces: `Money`
- Produces: `Movement`
- Produces: `DailyLimitPolicy`
- Produces: `FundsTransfer`
- Produces: `AccountRepository`
- Produces: `MovementRepository`

Esta tarea no toca Spring, la base ni a Clientes: todos sus tests son `*Test`.

- [ ] **Step 1: Tests del límite diario que fallan.**

```java
class DailyLimitTest {
    private static final Instant NOON = Instant.parse("2026-12-31T17:00:00Z");  // 12:00 en Lima
    private static final DailyLimitPolicy LIMITS = new DailyLimitPolicy(
            Map.of(Currency.PEN, new BigDecimal("5000.00"), Currency.USD, new BigDecimal("1500.00")),
            ZoneId.of("America/Lima"));

    @ParameterizedTest
    @CsvSource({"PEN, 5000.00", "USD, 1500.00"})
    void allowsExactlyTheLimit(Currency currency, String limit) {
        Account account = funded(currency, "10000.00");
        account.withdraw(money(limit, currency), LIMITS, NOON);
        assertRule(AccountRule.DAILY_LIMIT_EXCEEDED, () -> account.withdraw(money("0.01", currency), LIMITS, NOON));
        assertThat(account.balance()).isEqualTo(money("10000.00", currency).minus(money(limit, currency)));
    }

    @ParameterizedTest
    @CsvSource({"2026-12-31T04:59:59.999Z, 2026-12-31T05:00:00Z",   // cambio de día
                "2026-11-01T04:59:59.999Z, 2026-11-01T05:00:00Z",   // de mes
                "2027-01-01T04:59:59.999Z, 2027-01-01T05:00:00Z"})  // de año
    void startsAgainAtMidnightInLima(Instant before, Instant midnight) {
        Account account = funded(Currency.PEN, "10000.00");
        account.withdraw(money("5000.00", Currency.PEN), LIMITS, before.minusSeconds(60));
        assertRule(AccountRule.DAILY_LIMIT_EXCEEDED, () -> account.withdraw(money("0.01", Currency.PEN), LIMITS, before));
        account.withdraw(money("5000.00", Currency.PEN), LIMITS, midnight);
        assertThat(account.balance()).isEqualTo(money("0.00", Currency.PEN));
    }

    @Test
    void aClockThatGoesBackDoesNotStartAgain() {
        Account account = funded(Currency.PEN, "10000.00");
        account.withdraw(money("5000.00", Currency.PEN), LIMITS, NOON);
        assertRule(AccountRule.DAILY_LIMIT_EXCEEDED,
                () -> account.withdraw(money("0.01", Currency.PEN), LIMITS, NOON.minus(1, ChronoUnit.DAYS)));
    }

    @Test
    void onlyAcceptedOutflowsCount() {
        Account account = funded(Currency.PEN, "6000.00");
        assertRule(AccountRule.INSUFFICIENT_FUNDS, () -> account.withdraw(money("6000.01", Currency.PEN), LIMITS, NOON));
        account.deposit(money("4000.00", Currency.PEN), NOON);
        account.withdraw(money("5000.00", Currency.PEN), LIMITS, NOON);
    }

    @Test
    void comparesTodaysOutflowWithTheCurrentLimit() {
        Account account = funded(Currency.PEN, "10000.00");
        account.withdraw(money("3000.00", Currency.PEN), LIMITS, NOON);
        DailyLimitPolicy lower = new DailyLimitPolicy(
                Map.of(Currency.PEN, new BigDecimal("2000.00"), Currency.USD, BigDecimal.ONE), ZoneId.of("America/Lima"));
        assertRule(AccountRule.DAILY_LIMIT_EXCEEDED, () -> account.withdraw(money("0.01", Currency.PEN), lower, NOON));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "0.001", "1000000000000"})
    void rejectsInvalidLimits(BigDecimal limit) {
        assertThatIllegalArgumentException().isThrownBy(() -> new DailyLimitPolicy(
                Map.of(Currency.PEN, limit, Currency.USD, BigDecimal.ONE), ZoneId.of("America/Lima")));
    }

    @Test
    void needsALimitForEveryCurrency() {
        assertThatIllegalArgumentException().isThrownBy(
                () -> new DailyLimitPolicy(Map.of(Currency.PEN, BigDecimal.ONE), ZoneId.of("America/Lima")));
    }
}
```

  `funded`, `money` y `assertRule` van en una clase auxiliar de test del mismo paquete, `AccountFixtures`, que usan también los siguientes.

- [ ] **Step 2: Tests de estados que fallan.** En `AccountStatusTest`, un test por fila:

| Situación | Acción | Resultado | Eventos |
|---|---|---|---|
| Activa | `freeze(BANK_ORDER)` | `FROZEN` | `AccountFrozen` |
| Congelada por `BANK_ORDER` | `freeze(BANK_ORDER)` | Igual | Ninguno |
| Congelada por `BANK_ORDER` | `freeze(HOLDER_SUSPENDED)` | `FROZEN`, dos motivos | Ninguno |
| Dos motivos | `unfreeze(HOLDER_SUSPENDED)` | `FROZEN`, queda `BANK_ORDER` | Ninguno |
| Solo `HOLDER_SUSPENDED` | `unfreeze(BANK_ORDER)` | Igual | Ninguno |
| Un motivo | `unfreeze` de ese motivo | `ACTIVE` | `AccountUnfrozen` |
| Congelada | `deposit` | Se acepta | Ninguno |
| Congelada, sin saldo suficiente | `withdraw` | `ACCOUNT_FROZEN`, antes que el saldo | Ninguno |
| Activa, saldo 0.00 | `close` | `CLOSED` | `AccountClosed` |
| Activa, saldo 0.01 | `close` | `ACCOUNT_NOT_EMPTY` | Ninguno |
| Congelada, saldo 0.00 | `close` | `ACCOUNT_FROZEN` | Ninguno |
| Cerrada | `close` | Igual | Ninguno |
| Cerrada | `deposit`, `withdraw`, `freeze`, `unfreeze` | `ACCOUNT_CLOSED` | Ninguno |

- [ ] **Step 3: Tests de transferencia que fallan.** En `FundsTransferTest`:
  - `movesTheMoneyWithLinkedMovements`: 100.00 y 5.00, transferir 40.00 → 60.00 y 45.00; `TRANSFER_OUT` y `TRANSFER_IN` con el mismo `transferId`.
  - `countsTowardsTheDailyLimitOfTheSourceOnly`: retiro de 3000.00 y transferencia de 2000.00 se aceptan; 0.01 más da `DAILY_LIMIT_EXCEEDED`; el destino conserva su límite completo.
  - `checksTheRulesInOrder`, quitando un problema cada vez: misma cuenta → origen cerrado o congelado → destino cerrado → moneda → saldo → límite. Tras cada rechazo, ningún saldo cambia.
  - `aFrozenTargetReceivesMoney`.
  - `eachAccountHasItsOwnLimit`: dos cuentas del mismo titular; tras agotar 5000.00 PEN en una, la otra retira 5000.00.
  - Se adaptan además `MoneyTest` y `AccountTest`. En `MoneyTest` se añade: sumar monedas distintas da `CURRENCY_MISMATCH`, y un saldo puede superar 999999999999.99.
- [ ] **Step 4: Ejecutar.** `./mvnw -q test`. Esperado: no compila.
- [ ] **Step 5: Implementar.**

```java
public record AccountFrozen(UUID accountId, Instant occurredAt) {}    // igual AccountUnfrozen y AccountClosed
public enum FreezeReason { HOLDER_SUSPENDED, BANK_ORDER }
public enum AccountStatus { ACTIVE, FROZEN, CLOSED }
public record AccountHolder(UUID customerId, String name) {}

public record Money(BigDecimal amount, Currency currency) {           // escala 2 y nunca negativo
    public static final String PATTERN;                               // el actual
    public static Money zero(Currency currency);
    public static Money forOperation(BigDecimal amount, Currency currency); // > 0, 12 enteros y 2 decimales; no redondea
    public Money plus(Money other);
    public Money minus(Money other);
    public boolean isGreaterThan(Money other);
    public String format();
}
public record DailyOutflow(LocalDate day, Money amount) {
    public static DailyOutflow none(Currency currency);               // LocalDate.EPOCH y cero
    public DailyOutflow plus(LocalDate day, Money amount);            // un día posterior empieza en cero; uno anterior no
}
public final class DailyLimitPolicy {
    public DailyLimitPolicy(Map<Currency, BigDecimal> limits, ZoneId zone);
    Money limitFor(Currency currency);
    LocalDate dayOf(Instant at);
}
public final class Account extends AggregateRoot {
    public static Account open(AccountNumber number, AccountHolder holder, Currency currency, Instant at);
    public static Account restore(AccountId id, AccountNumber number, AccountHolder holder, Money balance, DailyOutflow outflow, Set<FreezeReason> reasons, Instant closedAt, Instant createdAt);
    public Movement deposit(Money amount, Instant at);
    public Movement withdraw(Money amount, DailyLimitPolicy limits, Instant at);
    Movement transferOut(Money amount, UUID transferId, DailyLimitPolicy limits, Instant at);
    Movement transferIn(Money amount, UUID transferId, Instant at);
    public void freeze(FreezeReason reason, Instant at);
    public void unfreeze(FreezeReason reason, Instant at);
    public void close(Instant at);
    public AccountStatus status();                                    // derivado de closedAt y de los motivos
}
public final class FundsTransfer {                                    // sin estado
    public record Result(UUID transferId, Movement out, Movement in) {}
    public static void requireDifferentAccounts(AccountId source, AccountId target);
    public Result transfer(Account source, Account target, BigDecimal amount, DailyLimitPolicy limits, Instant at);
}
public interface AccountRepository {
    AccountNumber nextNumber();
    void add(Account account);
    void save(Account account);
    Optional<Account> find(AccountId id);
    List<Account> findByHolder(UUID customerId);                      // las más recientes primero
    Optional<Account> lock(AccountId id);
    List<Account> lockAll(Collection<AccountId> ids);                 // ORDER BY id FOR UPDATE
    List<Account> lockOpenByHolder(UUID customerId);                  // no cerradas, mismo orden
}
public interface MovementRepository {
    Movement add(Movement movement);                                  // devuelve el movimiento con su id
    Page findByAccount(AccountId id, int page, int size);
    record Page(List<Movement> items, int page, int size, long totalItems) {}
}
```

  - `AccountRule`: `INSUFFICIENT_FUNDS`, `CURRENCY_MISMATCH`, `SAME_ACCOUNT_TRANSFER` (mensajes actuales); `CUSTOMER_SUSPENDED` "El cliente está suspendido"; `ACCOUNT_FROZEN` "La cuenta está congelada"; `ACCOUNT_CLOSED` "La cuenta está cerrada"; `ACCOUNT_NOT_EMPTY` "La cuenta todavía tiene saldo"; `DAILY_LIMIT_EXCEEDED` "La operación supera el límite diario de la cuenta".
  - Orden en un cargo: estado, moneda, saldo, límite. Ninguna comprobación modifica nada antes de que pasen todas.
  - `Account.open` genera el id. `Movement` solo se crea desde `Account`, y se reconstruye con `Movement.restore(...)`.
- [ ] **Step 6: Verificar.** `./mvnw -q test`. Esperado: código de salida 0.
- [ ] **Step 7: Commit.** `git add domain-driven-design && git commit -m "feat(ddd): add the accounts domain model"`

---

### Task 5: Cuentas: casos de uso, datos y API

**Files:**
- Create: `domain-driven-design/src/main/resources/db/migration/V2__create_accounts.sql`
- Modify: `domain-driven-design/src/main/resources/application.yaml`
- Create: `domain-driven-design/src/main/java/com/example/bank/accounts/package-info.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/accounts/AccountDirectory.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/accounts/AccountSummary.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/accounts/application/AccountHolders.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/accounts/application/AccountService.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/accounts/application/MoneyService.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/accounts/infrastructure/AccountEntity.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/accounts/infrastructure/MovementEntity.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/accounts/infrastructure/JpaAccountRepository.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/accounts/infrastructure/JpaMovementRepository.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/accounts/infrastructure/JpaAccountDirectory.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/accounts/infrastructure/CustomersTranslator.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/accounts/infrastructure/CustomerEventsListener.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/accounts/infrastructure/AccountsConfiguration.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/accounts/web/AccountController.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/accounts/web/MovementController.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/accounts/web/TransferController.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/support/TestAccounts.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/accounts/application/AccountServiceIT.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/accounts/application/MoneyServiceIT.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/accounts/infrastructure/AccountPersistenceIT.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/accounts/infrastructure/DailyLimitConfigurationTest.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/accounts/infrastructure/HolderSuspensionIT.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/accounts/web/AccountControllersTest.java`

**Interfaces:**
- Consumes: `NotFoundException`
- Consumes: `SystemTime`
- Consumes: `DomainEvents`
- Consumes: `ApiErrors`
- Consumes: `TextOnlyDeserializer`
- Consumes: `IntegrationTest`
- Consumes: `Concurrently`
- Consumes: `CustomerService`
- Consumes: `CustomerSuspended`
- Consumes: `CustomerReactivated`
- Consumes: `CustomerDirectory`
- Consumes: `TestCustomers`
- Consumes: `Account`
- Consumes: `AccountId`
- Consumes: `AccountHolder`
- Consumes: `AccountRule`
- Consumes: `FreezeReason`
- Consumes: `Currency`
- Consumes: `Money`
- Consumes: `Movement`
- Consumes: `FundsTransfer`
- Consumes: `DailyLimitPolicy`
- Consumes: `AccountRepository`
- Consumes: `MovementRepository`
- Produces: `AccountDirectory`
- Produces: `AccountSummary`
- Produces: `AccountService`
- Produces: `MoneyService`
- Produces: `TestAccounts`

- [ ] **Step 1: Tests que fallan.** `TestAccounts` es un `@Component`: `open(String currency, String deposit)` y `openFor(UUID customerId, String currency, String deposit)` devuelven el id. `HolderSuspensionIT`:

```java
@Test
void reactivatingOnlyUndoesTheSuspension() {
    UUID customer = customers.register();
    UUID active = accounts.openFor(customer, "PEN", "10.00");
    UUID frozenBefore = accounts.openFor(customer, "PEN", "10.00");
    UUID frozenDuring = accounts.openFor(customer, "PEN", "10.00");
    UUID closed = accounts.openFor(customer, "PEN", "0");
    accountService.freeze(frozenBefore);
    accountService.close(closed);

    customerService.suspend(customer);
    accountService.freeze(frozenDuring);
    assertThat(statuses(active, frozenBefore, frozenDuring, closed)).containsExactly("FROZEN", "FROZEN", "FROZEN", "CLOSED");

    customerService.reactivate(customer);
    assertThat(statuses(active, frozenBefore, frozenDuring, closed)).containsExactly("ACTIVE", "FROZEN", "FROZEN", "CLOSED");
}
```

  Además:

| Clase | Casos |
|---|---|
| `HolderSuspensionIT` | Suspender sin cuentas funciona; repetir no cambia nada; un suspendido no abre cuentas (`CUSTOMER_SUSPENDED`, sin fila nueva) y sí lista las suyas |
| `AccountPersistenceIT` | Ida y vuelta de una cuenta congelada con dos motivos y salida del día, y de una cerrada; `lockAll` devuelve `1…` antes que `f…`; el `CHECK` rechaza una cerrada con saldo o con motivos; más los casos de `SchemaIT` y `PersistenceIT`, sin la clave foránea a cliente |
| `MoneyServiceIT` | Los actuales, con `DAILY_LIMIT_EXCEEDED` en el orden de reglas, y diez retiros simultáneos de 1000.00 PEN con saldo 20000.00: se aceptan cinco. En `failedCreditLeavesNoTrace` se comprueba también que la salida del día no cambia |
| `AccountServiceIT` | Los actuales, más congelar, descongelar y cerrar, repetidos, sin segundo evento |
| `DailyLimitConfigurationTest` | `ApplicationContextRunner`: `0`, `-1`, `abc` y una moneda ausente impiden arrancar; con `PEN=100.00`, retirar 100.00 se acepta y 0.01 más da `DAILY_LIMIT_EXCEEDED` |
| `AccountControllersTest` | Los de `AccountControllerTest` y `MoneyControllersTest`, `GET /customers/{id}/accounts`, los tres endpoints nuevos, cada error de la sección 11, `503`, y que la respuesta de cuenta no incluye `customerId` |

- [ ] **Step 2: Ejecutar.** `./mvnw -q test-compile`. Esperado: no compila.
- [ ] **Step 3: Implementar.**

```java
public record AccountSummary(UUID id, String holderName, Standing standing) { public enum Standing { ACTIVE, FROZEN, CLOSED } }
public interface AccountDirectory {
    Optional<AccountSummary> find(UUID accountId);
    Optional<AccountSummary> findLocked(UUID accountId);              // FOR UPDATE; exige transacción
}
public interface AccountHolders {                                     // lo que Cuentas necesita de Clientes, en sus palabras
    AccountHolder requireAbleToOpen(UUID customerId);                 // bloquea; CUSTOMER_NOT_FOUND o CUSTOMER_SUSPENDED
    void requireExisting(UUID customerId);
}
@Service public class AccountService {
    public Account open(UUID customerId, Currency currency);
    public Account get(UUID accountId);
    public List<Account> listByHolder(UUID customerId);
    public MovementRepository.Page movements(UUID accountId, int page, int size);
    public Account freeze(UUID accountId);                            // BANK_ORDER
    public Account unfreeze(UUID accountId);                          // BANK_ORDER
    public Account close(UUID accountId);
    public void freezeAllOf(UUID customerId);                         // HOLDER_SUSPENDED
    public void unfreezeAllOf(UUID customerId);
}
@Service public class MoneyService {
    public Movement deposit(UUID accountId, BigDecimal amount);
    public Movement withdraw(UUID accountId, BigDecimal amount);
    public FundsTransfer.Result transfer(UUID sourceId, UUID targetId, BigDecimal amount);
}
```

  - Tablas `accounts.account` y `accounts.movement` según la sección 10. `freeze_reasons varchar(20)[] NOT NULL DEFAULT '{}'`.
  - Configuración: `accounts.daily-limit.PEN: ${DAILY_LIMIT_PEN:5000.00}` y `accounts.daily-limit.USD: ${DAILY_LIMIT_USD:1500.00}`.
  - `CustomersTranslator` implementa `AccountHolders` y es la capa anticorrupción. Solo él y `CustomerEventsListener` importan `com.example.bank.customers`.
  - `freezeAllOf` bloquea todas las cuentas, las cambia y las guarda, y solo después publica los eventos.
  - `transfer`: `requireDifferentAccounts`, `lockAll`, existencia (origen y después destino), hora, `FundsTransfer`, guardar.
  - `package-info`: `@ApplicationModule(allowedDependencies = {"customers", "shared"})`.
- [ ] **Step 4: Verificar.** `./mvnw -q verify`. Esperado: código de salida 0.
- [ ] **Step 5: Commit.** `git add domain-driven-design && git commit -m "feat(ddd): add the accounts use cases, persistence and API"`

---

### Task 6: Contexto Tarjetas

**Files:**
- Create: `domain-driven-design/src/main/resources/db/migration/V3__create_cards.sql`
- Modify: `domain-driven-design/src/main/resources/application.yaml`
- Create: `domain-driven-design/src/main/java/com/example/bank/cards/package-info.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/cards/domain/Card.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/cards/domain/CardId.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/cards/domain/CardNumber.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/cards/domain/CardFingerprint.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/cards/domain/CardholderName.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/cards/domain/ExpirationDate.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/cards/domain/BlockReason.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/cards/domain/CardStatus.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/cards/domain/CardRule.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/cards/domain/CardRepository.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/cards/application/CardService.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/cards/application/CardAccounts.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/cards/application/Fingerprinter.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/cards/application/IssuedCard.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/cards/infrastructure/HmacFingerprinter.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/cards/infrastructure/CardEntity.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/cards/infrastructure/JpaCardRepository.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/cards/infrastructure/AccountsTranslator.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/cards/infrastructure/AccountEventsListener.java`
- Create: `domain-driven-design/src/main/java/com/example/bank/cards/web/CardController.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/cards/domain/CardNumberTest.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/cards/domain/CardTest.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/cards/application/CardServiceTest.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/cards/application/CardServiceIT.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/cards/infrastructure/HmacFingerprinterTest.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/cards/infrastructure/CardPersistenceIT.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/cards/infrastructure/AccountEventsIT.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/cards/web/CardControllerTest.java`

**Interfaces:**
- Consumes: `AggregateRoot`
- Consumes: `BusinessRule`
- Consumes: `NotFoundException`
- Consumes: `SystemTime`
- Consumes: `ApiErrors`
- Consumes: `IntegrationTest`
- Consumes: `Concurrently`
- Consumes: `CustomerService`
- Consumes: `TestCustomers`
- Consumes: `AccountDirectory`
- Consumes: `AccountSummary`
- Consumes: `AccountFrozen`
- Consumes: `AccountUnfrozen`
- Consumes: `AccountClosed`
- Consumes: `AccountService`
- Consumes: `TestAccounts`
- Produces: `CardService`

- [ ] **Step 1: Tests que fallan.** `CardTest`, un caso por fila:

| Motivos | Acción | Resultado |
|---|---|---|
| Ninguno | `block(CARDHOLDER_REQUEST)` | `BLOCKED` |
| `CARDHOLDER_REQUEST` | `block(ACCOUNT_FROZEN)` | `BLOCKED`, dos motivos |
| Dos motivos | `unblock(ACCOUNT_FROZEN)` | `BLOCKED`, queda `CARDHOLDER_REQUEST` |
| `ACCOUNT_FROZEN` | `unblock(CARDHOLDER_REQUEST)` | Igual |
| Un motivo | `unblock` de ese motivo | `ACTIVE` |
| Cualquiera | `cancel`, dos veces | `CANCELLED`, sin motivos |
| Cancelada | `block` o `unblock` | `CARD_CANCELLED` |

  Se copian `CardNumberTest` y `CardFingerprintTest` (como `HmacFingerprinterTest`) y se adaptan `CardServiceTest`, `CardServiceIT`, `CardPersistenceIT`, `CardSchemaIT` y `CardControllerTest`. `AccountEventsIT`:

```java
@Test
void theCardFollowsTheAccountWithoutLosingItsOwnBlock() {
    UUID account = accounts.open("PEN", "0");
    UUID card = cards.issue(account).card().id().value();

    accountService.freeze(account);
    assertThat(reasons(card)).containsExactly("ACCOUNT_FROZEN");
    cards.block(card);
    accountService.unfreeze(account);
    assertThat(reasons(card)).containsExactly("CARDHOLDER_REQUEST");
    cards.unblock(card);
    assertThat(cards.get(card).status()).isEqualTo(CardStatus.ACTIVE);

    accountService.close(account);
    assertThat(cards.get(card).status()).isEqualTo(CardStatus.CANCELLED);
}
```

  Y además: una cuenta sin tarjeta se congela y se cierra; una tarjeta cancelada durante la suspensión sigue cancelada al reactivar; emitir en cuenta congelada da `ACCOUNT_FROZEN` y en cerrada `ACCOUNT_CLOSED`; emitir comprueba el estado de la cuenta antes que `ACTIVE_CARD_EXISTS`.

- [ ] **Step 2: Ejecutar.** `./mvnw -q test-compile`. Esperado: no compila.
- [ ] **Step 3: Implementar.**

```java
public enum BlockReason { CARDHOLDER_REQUEST, ACCOUNT_FROZEN }
public final class Card extends AggregateRoot {
    public static Card issue(UUID accountId, CardholderName name, CardNumber number, CardFingerprint fingerprint, Instant at);
    public static Card restore(CardId id, UUID accountId, CardholderName name, String lastFour, CardFingerprint fingerprint, ExpirationDate expiresOn, Set<BlockReason> reasons, Instant cancelledAt, Instant createdAt);
    public void block(BlockReason reason);
    public void unblock(BlockReason reason);
    public void cancel(Instant at);
    public CardStatus status();
    public boolean isOpen();                                          // no cancelada
}
public interface CardRepository {
    boolean add(Card card);                                           // false si la huella ya existe
    void save(Card card);
    Optional<Card> find(CardId id);
    Optional<Card> lock(CardId id);
    Optional<Card> lockOpenOf(UUID accountId);
    boolean hasOpenCard(UUID accountId);
    List<Card> findByAccount(UUID accountId);
}
public interface CardAccounts {                                       // lo que Tarjetas necesita de Cuentas
    CardholderName requireAbleToHaveCards(UUID accountId);            // bloquea; ACCOUNT_NOT_FOUND, ACCOUNT_FROZEN o ACCOUNT_CLOSED
    void requireExisting(UUID accountId);
}
public interface Fingerprinter { CardFingerprint of(CardNumber number); }
@Service public class CardService {
    public IssuedCard issue(UUID accountId);
    public Card get(UUID cardId);
    public List<Card> list(UUID accountId);
    public Card block(UUID cardId);                                   // CARDHOLDER_REQUEST; igual unblock
    public Card unblock(UUID cardId);
    public Card cancel(UUID cardId);
    public void accountFrozen(UUID accountId);
    public void accountUnfrozen(UUID accountId);
    public void accountClosed(UUID accountId);
}
```

  - `CardRule`: `ACTIVE_CARD_EXISTS` y `CARD_CANCELLED` con sus mensajes actuales, y `ACCOUNT_FROZEN` y `ACCOUNT_CLOSED` con los de Cuentas.
  - Tabla `cards.card` según la sección 10. `cards.fingerprint-key` se copia de la configuración actual, con su aviso al arrancar.
  - Solo `AccountsTranslator` y `AccountEventsListener` importan `com.example.bank.accounts`. `package-info`: `@ApplicationModule(allowedDependencies = {"accounts", "shared"})`.
- [ ] **Step 4: Verificar.** `./mvnw -q verify`. Esperado: código de salida 0.
- [ ] **Step 5: Commit.** `git add domain-driven-design && git commit -m "feat(ddd): add the cards context"`

---

### Task 7: Carreras, fallos y recorrido completo

**Files:**
- Test: `domain-driven-design/src/test/java/com/example/bank/ConcurrencyIT.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/FailureIT.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/LockTimeoutIT.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/SchemaBoundariesIT.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/BankApiIT.java`

**Interfaces:**
- Consumes: `CustomerService`
- Consumes: `AccountService`
- Consumes: `MoneyService`
- Consumes: `CardService`
- Consumes: `Concurrently`
- Consumes: `TestAccounts`
- Consumes: `TestCustomers`
- Consumes: `IntegrationTest`
- Produces: `ConcurrencyIT`
- Produces: `FailureIT`

Si un test descubre un defecto, se corrige en el contexto que corresponda, dentro de esta tarea, y se explica en el informe.

- [ ] **Step 1: Carreras deterministas.** Un método auxiliar ejecuta `first` en una transacción que no confirma, lanza `second` en otro hilo, espera hasta que PostgreSQL muestre un bloqueo no concedido, confirma `first` y devuelve el resultado de `second`:

```java
private <T> Future<T> whileUncommitted(Runnable first, Callable<T> second) throws Exception {
    return transaction.execute(status -> {
        first.run();
        Future<T> waiting = executor.submit(second);
        awaitWaitingLock();   // pg_locks where not granted, como someTransactionWaitsForALock de CardServiceIT; falla a los 5 s
        return waiting;
    });   // al salir se confirma, y second continúa
}
```

| `first` | `second` | Resultado |
|---|---|---|
| Abrir cuenta | Suspender | La cuenta nueva queda `FROZEN` |
| Suspender | Abrir cuenta | `CUSTOMER_SUSPENDED`, sin cuenta nueva |
| Emitir tarjeta | Congelar | La tarjeta queda `BLOCKED` |
| Congelar | Emitir tarjeta | `ACCOUNT_FROZEN`, sin tarjeta |
| Emitir tarjeta | Cerrar | La tarjeta queda `CANCELLED` |
| Cerrar | Emitir tarjeta | `ACCOUNT_CLOSED` |
| Suspender | Cambiar contacto | Contacto nuevo y cliente `SUSPENDED` |
| Congelar | Desbloquear la tarjeta | `BLOCKED` con `ACCOUNT_FROZEN` |
| Desbloquear la tarjeta | Congelar | `BLOCKED` con `ACCOUNT_FROZEN` |
| Congelar | Retirar | `ACCOUNT_FROZEN`, sin movimiento |

- [ ] **Step 2: Carreras repetidas.** `suspendingDuringTransfersNeverDeadlocks`: dos cuentas del mismo cliente con ids `10000000-…` y `f0000000-…`, insertadas con `JdbcTemplate`; 4 tareas de 25 transferencias de 1.00 en ambos sentidos y otra que suspende y reactiva 25 veces. Se acepta `ACCOUNT_FROZEN`; cualquier otro error falla. Al final, el dinero total no cambia y cada saldo coincide con sus movimientos. `simultaneousIssuesCreateASingleCard`: diez emisiones, una tarjeta.
- [ ] **Step 3: Fallos.** En `FailureIT`, con un trigger como el de `failedCreditLeavesNoTrace` que rechaza cambios en `cards.card`: suspender a un cliente con dos cuentas y una tarjeta lanza un error, y el cliente sigue `ACTIVE`, sus cuentas `ACTIVE` y la tarjeta `ACTIVE`. Lo mismo al congelar y al cerrar.
- [ ] **Step 4: Bloqueo agotado.** `LockTimeoutIT` con la propiedad `DB_LOCK_TIMEOUT_MS=200`: con la cuenta bloqueada en otra transacción, `POST /accounts/{id}/withdrawals` responde `503 TEMPORARILY_UNAVAILABLE` y no cambia nada.
- [ ] **Step 5: Límites en la base.**

```java
@Test
void noForeignKeyCrossesContexts() {
    assertThat(jdbc.queryForList("""
            select conname from pg_constraint
            join pg_class origin on origin.oid = conrelid
            join pg_class target on target.oid = confrelid
            where contype = 'f' and origin.relnamespace <> target.relnamespace
            """, String.class)).isEmpty();
}
```

  Y `eachContextOnlyMapsItsOwnTables`: con el metamodelo de JPA, el esquema de cada `@Table` es el nombre del contexto donde está la entidad. El SQL nativo de `src/main` se revisa a mano (`grep -rn nativeQuery`) y solo nombra tablas de su contexto; el resultado va en el informe.

- [ ] **Step 6: Recorrido por HTTP.** `BankApiIT` adapta `BankAccountApiIT`, `CardApiIT` y `CustomerApiIT`, y añade el ciclo suspender, reactivar, congelar y cerrar. Con `org.springframework.web` en `DEBUG`, el log no contiene documento, celular, correo ni número de tarjeta.
- [ ] **Step 7: Verificar.** `./mvnw -q verify`, y después tres veces `./mvnw -q verify -Dit.test=ConcurrencyIT -DskipTests` (omite los unitarios y ejecuta el IT). Esperado: siempre código de salida 0.
- [ ] **Step 8: Commit.** `git add domain-driven-design && git commit -m "test(ddd): cover races, failures and the whole journey"`

---

### Task 8: Postman, README y CHANGELOG

**Files:**
- Create: `domain-driven-design/README.md`
- Create: `domain-driven-design/CHANGELOG.md`
- Create: `domain-driven-design/postman/bank-ddd.postman_collection.json`
- Create: `domain-driven-design/postman/local.postman_environment.json`
- Create: `domain-driven-design/postman/scripts/collection.pre-request.js`
- Modify: `README.md`
- Test: `domain-driven-design/src/test/java/com/example/bank/postman/PostmanCollection.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/postman/PostmanCollectionTest.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/postman/PostmanCollectionIT.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/LiveApiIT.java`

**Interfaces:**
- Consumes: `CardService`
- Consumes: `IntegrationTest`
- Consumes: `ConcurrencyIT`
- Produces: `domain-driven-design/README.md`

- [ ] **Step 1: Generador.** Copiar `PostmanCollection` y sus dos tests. Colección "API del banco (DDD)", entorno "Banco DDD - local" y `baseUrl` `http://localhost:8081`.
- [ ] **Step 2: Scripts.** Copiar los actuales con estos cambios:
  - `collection.pre-request.js`: `customerId` exige `status === 'ACTIVE'`; `accountId` y `targetAccountId`, también.
  - `post-accounts-id-withdrawals.pre-request.js` y `post-transfers.pre-request.js`: usan siempre una cuenta de origen nueva, con saldo. Con la misma cuenta, tras 33 retiros de 150.00 en un día se superaría el límite diario.
  - `post-accounts-id-freeze.post-response.js`: un retiro da `422 ACCOUNT_FROZEN`; después descongela.
  - `post-accounts-id-withdrawals.post-response.js`: en una cuenta nueva con 6000.00, retirar 5000.00 responde `201`, y 0.01 más, `422 DAILY_LIMIT_EXCEEDED`.
  - `post-accounts-id-close`: el pre-request usa una cuenta nueva y vacía; el post-response comprueba `CLOSED` y que un depósito da `422 ACCOUNT_CLOSED`.
  - `post-customers-id-suspend.post-response.js`: abrir una cuenta da `422 CUSTOMER_SUSPENDED`; después reactiva.
- [ ] **Step 3: Generar.** `./mvnw -q verify -Dit.test=PostmanCollectionIT`. La primera vez falla y escribe la colección; revisarla y repetir. Esperado: código de salida 0.
- [ ] **Step 4: README del proyecto.** Los apartados del actual, con los puertos nuevos; cómo comprobar que 8081 está libre (`lsof -nP -iTCP:8081 -sTCP:LISTEN`); las dos formas de tener la base (crear `bank_ddd` en un servidor existente con `createdb`, o el `compose.yaml` propio), con el aviso de que borrar el volumen de un servidor compartido borra todas sus bases; `DB_LOCK_TIMEOUT_MS`, `DB_POOL_SIZE`, `DAILY_LIMIT_PEN` y `DAILY_LIMIT_USD`; un recorrido con curl que incluya congelar, superar el límite, suspender y cerrar; los límites conocidos de la sección 14, con la falta de autenticación al principio; y el enlace a `docs/README.md`. `LiveApiIT` ejecuta ese recorrido, como ahora.
- [ ] **Step 5: CHANGELOG y raíz.** `CHANGELOG.md` con `## [Unreleased]` y lo añadido. En el `README.md` de la raíz, la fila de DDD.
- [ ] **Step 6: Ejecutar la colección de verdad.** Con la API de DDD en marcha sobre `bank_ddd` recién creada en el servidor compartido:

```bash
docker exec bank-account-api-postgres-1 createdb -U bank bank_ddd   # si ya existe, detenerse e informar
DB_PORT=55432 ./mvnw spring-boot:run                                # en segundo plano
npx -y newman run postman/bank-ddd.postman_collection.json
npx -y newman run postman/bank-ddd.postman_collection.json
```

  Esperado: 0 fallos las dos veces. Al terminar, detener solo la API que arrancó esta tarea, por su PID. La base `bank_ddd` se conserva para el usuario.
- [ ] **Step 7: Verificar y commit.** `./mvnw -q verify`; `git add README.md domain-driven-design && git commit -m "docs(ddd): add the Postman collection and the README"`

---

### Task 9: Documentación que enseña y se comprueba

**Files:**
- Create: `domain-driven-design/docs/README.md`
- Create: `domain-driven-design/docs/01-conceptos.md`
- Create: `domain-driven-design/docs/02-negocio.md`
- Create: `domain-driven-design/docs/03-lenguaje-ubicuo.md`
- Create: `domain-driven-design/docs/04-contextos.md`
- Create: `domain-driven-design/docs/05-modelo-tactico.md`
- Create: `domain-driven-design/docs/06-arquitectura.md`
- Create: `domain-driven-design/docs/decisiones/001-tres-contextos.md`
- Create: `domain-driven-design/docs/decisiones/002-movimiento-fuera-de-la-cuenta.md`
- Create: `domain-driven-design/docs/decisiones/003-limite-diario-en-la-cuenta.md`
- Create: `domain-driven-design/docs/decisiones/004-transferencia-en-una-transaccion.md`
- Create: `domain-driven-design/docs/decisiones/005-eventos-sincronos.md`
- Create: `domain-driven-design/docs/decisiones/006-dominio-sin-jpa.md`
- Create: `domain-driven-design/docs/decisiones/007-limites-con-modulith.md`
- Create: `domain-driven-design/docs/decisiones/008-un-esquema-por-contexto.md`
- Test: `domain-driven-design/src/test/java/com/example/bank/docs/DocumentationTest.java`
- Test: `domain-driven-design/src/test/java/com/example/bank/docs/DocumentationIT.java`

**Interfaces:**
- Consumes: `ConcurrencyIT`
- Consumes: `FailureIT`
- Consumes: `domain-driven-design/README.md`
- Produces: None

- [ ] **Step 1: Tests que fallan.** Todos leen los `.md` de `docs`:

| Test | Comprueba |
|---|---|
| `DocumentationTest.everyTermExistsInItsContext` | En cada fila del glosario (`Término`, `Código`, `Contexto`, `Significado`), el código es una clase, método o componente de ese contexto. Exige al menos las 18 filas de la sección 4 |
| `everyLinkAndPathExists` | Enlaces relativos y rutas de código citadas |
| `everyInvariantHasItsTest` | La tabla `Invariante`, `Responsable`, `Test` de `05-modelo-tactico.md` tiene I1 a I7, y cada `Clase#método` existe |
| `everyPatternCardIsComplete` | Cada ficha de `01-conceptos.md` tiene: Qué problema resuelve, Teoría, Cómo se representa, En el código, Qué pasaría sin él, Cuándo no usarlo |
| `DocumentationIT.theErrorTableMatchesTheApi` | Los códigos de la tabla de errores de `06-arquitectura.md` son los de `/v3/api-docs`, en los dos sentidos |

- [ ] **Step 2: Ejecutar.** `./mvnw -q test -Dtest=DocumentationTest`. Esperado: FAIL, no existe `docs`.
- [ ] **Step 3: Escribir los documentos** según la sección 12, partiendo de la teoría y los diagramas del spec, actualizados con el código final:
  - `01`: una ficha por concepto del anexo, con enlace a la clase real. Los patrones no aplicados (CQRS, event sourcing, saga, outbox, núcleo compartido), con su motivo.
  - `02`: reglas, y flujos de retiro, transferencia, suspensión, reactivación, cierre y emisión.
  - `04`: qué es un contexto acotado y un mapa, cómo se construye, los nueve patrones de relación y los dos diagramas.
  - `05`: clases, estados, reglas para diseñar agregados y tabla de invariantes.
  - `06`: capas, tablas, API, concurrencia y una comparación con el proyecto por capas: dónde vive cada regla en uno y en otro. La otra carpeta se nombra sin enlazarla, para que esta funcione sola.
  - `decisiones`: Contexto, Alternativas, Decisión, Consecuencias y Qué la haría cambiar.
  - `README.md`: orden de lectura y las cuatro preguntas del criterio 40, sin la respuesta, con el documento donde se responde cada una.
- [ ] **Step 4: Dibujar los diagramas.** `npx -y @mermaid-js/mermaid-cli -i <archivo>.md -o <directorio temporal>/<archivo>.md` para cada documento, fuera del repo. Esperado: ningún error, y revisar las imágenes.
- [ ] **Step 5: Verificar y commit.** `./mvnw -q verify`; `git add domain-driven-design && git commit -m "docs(ddd): add the DDD guide and its tests"`
- [ ] **Step 6: Verificación final.** Cada proyecto por separado, y DDD desde una copia aislada:

```bash
copy=$(mktemp -d) && git archive HEAD domain-driven-design | tar -x -C "$copy"
(cd "$copy/domain-driven-design" && ./mvnw -q verify)
(cd layered-architecture && ./mvnw -q verify)
```

  Después, las dos API en marcha a la vez con `DB_PORT=55432`, en 8080 y 8081, responden en `/v3/api-docs`. Un cliente creado en DDD da `404` en la de capas. En la de capas solo se hacen consultas `GET`, porque `bank` tiene datos del usuario. Al terminar, detener solo las dos API que arrancó esta tarea.

---

## Cobertura del spec

| Criterios | Tareas |
|---|---|
| 1–4 | 3; la lista de cuentas, 5 |
| 5–12 | 4 y 5; la cancelación de la tarjeta en 9, 6 |
| 13–18 | 4 y 5 |
| 19–21 | 4 y 5 |
| 22–28 | 6 y 7 |
| 29–32 | 5, 6 y 7 |
| I1–I7 | 4 a 7; enlazadas en 9 |
| 33–36 | 2 y 7 |
| 37–40 | 9 |
| 41 | 1 y 9 |
| 42 y 43 | 9 |
| 44 y 45 | 8 |
