# API de cuenta bancaria Implementation Plan

> **For agentic workers:** execute this plan with the
> parallel-plan-executor Workflow (cys:run / the /cys:run-plan command).
> Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Construir una API REST de demo para abrir cuentas, mover dinero entre ellas y consultar movimientos, sin saldos negativos.

**Architecture:** Un servicio Spring Boot con paquetes `web`, `application` y `domain`. El saldo vive en la fila de la cuenta y cada cambio escribe un movimiento inmutable en la misma transacción, con bloqueo de fila. Flyway crea el esquema y Hibernate solo lo valida.

**Tech Stack:** Java 21, Spring Boot 4.2.1, Maven, PostgreSQL 18, Flyway, springdoc-openapi 3.3.1, JUnit, MockMvc, Testcontainers.

**Spec:** `docs/cys/specs/2026-12-27-api-cuenta-bancaria-design.md`

## Global Constraints

- Java `release` 21, compilado con JDK 21 o posterior; Maven Enforcer lo comprueba en la tarea 1.
- Spring Boot 4.2.1 y springdoc 3.3.1; las versiones que gestiona Spring Boot no se fijan a mano.
- Paquete raíz `com.example.bankaccount`. `domain` no depende de `application` ni de `web`; `application` no depende de `web`.
- Importes: `BigDecimal`, mayores que 0, 12 dígitos enteros y 2 decimales como máximo. Se rechazan, nunca se redondean.
- En JSON los importes son texto con 2 decimales (`"150.00"`); un número JSON se rechaza.
- Monedas: `PEN` y `USD`, sin conversión.
- Errores en `application/problem+json` con `code`: `VALIDATION_ERROR`, `ACCOUNT_NOT_FOUND`, `INSUFFICIENT_FUNDS`, `CURRENCY_MISMATCH`, `SAME_ACCOUNT_TRANSFER`, `INTERNAL_ERROR`.
- La paginación admite `page` de 0 a 1000000 (evita desbordar el desplazamiento) y `size` de 1 a 100.
- Tests `*Test`: sin Docker, con `./mvnw test`. Tests `*IT`: PostgreSQL 18 con Testcontainers, con `./mvnw verify`; Docker debe estar en marcha. No se usa H2.
- Si Docker no responde, la tarea se reporta como BLOCKED; no se sustituye PostgreSQL ni se omiten los tests.
- Código e identificadores en inglés; mensajes al usuario y documentación en español. Commits en inglés, Conventional Commits.

## Dependencias

```
1 ─┬─ 2 ─┬─ 4 ─┬─ 5 ─┬─ 8 ─┬─ 10
   └─ 3 ─┘     ├─ 6 ─┼─ 9 ─┴─ 11
               └─ 7 ─┘
```

La tarea 8 depende de 5 y 7; la 9, de 5, 6 y 7; la 10 y la 11, de 8 y 9.


---

### Task 1: Proyecto base

**Files:**
- Create: `pom.xml`
- Create: `mvnw`
- Create: `mvnw.cmd`
- Create: `.mvn/wrapper/maven-wrapper.properties`
- Create: `compose.yaml`
- Create: `src/main/java/com/example/bankaccount/BankAccountApplication.java`
- Create: `src/main/resources/application.yaml`
- Modify: `.gitignore`

**Interfaces:**
- Consumes: None
- Produces: `pom.xml`
- Produces: `BankAccountApplication`

Es configuración, sin lógica que probar: la verificación es que compile, que el enforcer se ejecute y que el archivo de Compose sea válido.

- [ ] **Step 1: Crear los archivos del proyecto**

`pom.xml`:

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>

    <parent>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-parent</artifactId>
        <version>4.2.1</version>
        <relativePath/>
    </parent>

    <groupId>com.example</groupId>
    <artifactId>bank-account-api</artifactId>
    <version>0.1.0-SNAPSHOT</version>
    <name>bank-account-api</name>
    <description>Demo REST API for bank accounts and money movements</description>

    <properties>
        <java.version>21</java.version>
        <springdoc.version>3.3.1</springdoc.version>
    </properties>

    <dependencies>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-webmvc</artifactId>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-validation</artifactId>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-data-jpa</artifactId>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-flyway</artifactId>
        </dependency>
        <dependency>
            <groupId>org.flywaydb</groupId>
            <artifactId>flyway-database-postgresql</artifactId>
        </dependency>
        <dependency>
            <groupId>org.springdoc</groupId>
            <artifactId>springdoc-openapi-starter-webmvc-ui</artifactId>
            <version>${springdoc.version}</version>
        </dependency>
        <dependency>
            <groupId>org.postgresql</groupId>
            <artifactId>postgresql</artifactId>
            <scope>runtime</scope>
        </dependency>

        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-webmvc-test</artifactId>
            <scope>test</scope>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-testcontainers</artifactId>
            <scope>test</scope>
        </dependency>
        <dependency>
            <groupId>org.testcontainers</groupId>
            <artifactId>testcontainers-postgresql</artifactId>
            <scope>test</scope>
        </dependency>
    </dependencies>

    <build>
        <plugins>
            <plugin>
                <groupId>org.springframework.boot</groupId>
                <artifactId>spring-boot-maven-plugin</artifactId>
            </plugin>
            <plugin>
                <groupId>org.apache.maven.plugins</groupId>
                <artifactId>maven-enforcer-plugin</artifactId>
                <executions>
                    <execution>
                        <id>enforce-java</id>
                        <goals>
                            <goal>enforce</goal>
                        </goals>
                        <configuration>
                            <rules>
                                <requireJavaVersion>
                                    <version>[21,)</version>
                                    <message>Se necesita un JDK 21 o posterior.</message>
                                </requireJavaVersion>
                            </rules>
                        </configuration>
                    </execution>
                </executions>
            </plugin>
            <plugin>
                <groupId>org.apache.maven.plugins</groupId>
                <artifactId>maven-failsafe-plugin</artifactId>
                <executions>
                    <execution>
                        <goals>
                            <goal>integration-test</goal>
                            <goal>verify</goal>
                        </goals>
                    </execution>
                </executions>
            </plugin>
        </plugins>
    </build>
</project>
```

`compose.yaml`:

```yaml
name: bank-account-api

services:
  postgres:
    image: postgres:18-alpine
    environment:
      POSTGRES_DB: bank
      POSTGRES_USER: bank
      POSTGRES_PASSWORD: bank
    ports:
      - "127.0.0.1:5432:5432"
    volumes:
      - postgres-data:/var/lib/postgresql
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U bank -d bank"]
      interval: 5s
      timeout: 3s
      retries: 10

volumes:
  postgres-data:
```

`src/main/resources/application.yaml`:

```yaml
spring:
  application:
    name: bank-account-api
  datasource:
    url: ${DB_URL:jdbc:postgresql://localhost:5432/bank}
    username: ${DB_USERNAME:bank}
    password: ${DB_PASSWORD:bank}
  jpa:
    open-in-view: false
    hibernate:
      ddl-auto: validate

server:
  port: 8080
```

`src/main/java/com/example/bankaccount/BankAccountApplication.java`:

```java
package com.example.bankaccount;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class BankAccountApplication {

    public static void main(String[] args) {
        SpringApplication.run(BankAccountApplication.class, args);
    }
}
```

- [ ] **Step 2: Ignorar los artefactos de build**

Añadir estas líneas al final de `.gitignore`, sin tocar las que ya existen:

```
target/
.idea/
*.iml
.DS_Store
```

- [ ] **Step 3: Generar el wrapper de Maven**

Run: `mvn -B -N wrapper:wrapper -Dmaven=3.10.0`
Expected: BUILD SUCCESS; aparecen `mvnw`, `mvnw.cmd` y `.mvn/wrapper/maven-wrapper.properties`.

- [ ] **Step 4: Verificar**

Run: `./mvnw -B test-compile && docker compose config -q`
Expected: BUILD SUCCESS, con la línea `enforcer:...:enforce (enforce-java)` en la salida, y Compose sin errores.

- [ ] **Step 5: Commit**

```bash
git add pom.xml mvnw mvnw.cmd .mvn/wrapper/maven-wrapper.properties compose.yaml .gitignore src/main
git commit -m "build: scaffold Spring Boot project"
```


---

### Task 2: Reglas de importes

**Files:**
- Create: `src/main/java/com/example/bankaccount/domain/Money.java`
- Test: `src/test/java/com/example/bankaccount/domain/MoneyTest.java`

**Interfaces:**
- Consumes: `pom.xml`
- Produces: `Money` — PATTERN, ZERO, parse(String), requireValid(BigDecimal) y format(BigDecimal)

- [ ] **Step 1: Escribir el test**

`src/test/java/com/example/bankaccount/domain/MoneyTest.java`:

```java
package com.example.bankaccount.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class MoneyTest {

    @ParameterizedTest
    @CsvSource({"150,150.00", "150.5,150.50", "150.50,150.50", "0.01,0.01",
            "999999999999.99,999999999999.99"})
    void parsesValidAmountsWithTwoDecimals(String text, String expected) {
        assertThat(Money.parse(text)).isEqualTo(new BigDecimal(expected));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "0", "0.00", "-1", "+1", "1.234", "1.000", "1e3", "1,50", ".5",
            "5.", " 1", "1000000000000", "abc"})
    void rejectsInvalidText(String text) {
        assertThatIllegalArgumentException().isThrownBy(() -> Money.parse(text));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"0", "-0.01", "0.001", "1000000000000"})
    void rejectsInvalidNumbersInsteadOfRounding(BigDecimal amount) {
        assertThatIllegalArgumentException().isThrownBy(() -> Money.requireValid(amount));
    }

    @Test
    void formatsWithTwoDecimalsAndWithoutExponent() {
        assertThat(Money.format(new BigDecimal("1E+3"))).isEqualTo("1000.00");
        assertThat(Money.format(BigDecimal.ZERO)).isEqualTo("0.00");
    }
}
```

- [ ] **Step 2: Comprobar que falla**

Run: `./mvnw -B test -Dtest=MoneyTest`
Expected: FAIL, no compila porque `Money` no existe.

- [ ] **Step 3: Implementar**

`src/main/java/com/example/bankaccount/domain/Money.java`:

```java
package com.example.bankaccount.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Reglas de los importes: mayores que 0, hasta 12 dígitos enteros y 2 decimales. */
public final class Money {

    /** Formato de texto admitido. Sirve también para validar las peticiones. */
    public static final String PATTERN = "(?=.*[1-9])[0-9]{1,12}(\\.[0-9]{1,2})?";

    public static final BigDecimal ZERO = new BigDecimal("0.00");

    private static final int SCALE = 2;
    private static final BigDecimal LIMIT = new BigDecimal("1000000000000");

    private Money() {
    }

    public static BigDecimal parse(String text) {
        if (text == null || !text.matches(PATTERN)) {
            throw new IllegalArgumentException("Importe no válido");
        }
        return requireValid(new BigDecimal(text));
    }

    /** Devuelve el importe con escala 2. Rechaza los no válidos; nunca redondea. */
    public static BigDecimal requireValid(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0 || amount.compareTo(LIMIT) >= 0
                || amount.stripTrailingZeros().scale() > SCALE) {
            throw new IllegalArgumentException("Importe no válido");
        }
        return amount.setScale(SCALE, RoundingMode.UNNECESSARY);
    }

    public static String format(BigDecimal amount) {
        return amount.setScale(SCALE, RoundingMode.UNNECESSARY).toPlainString();
    }
}
```

- [ ] **Step 4: Comprobar que pasa**

Run: `./mvnw -B test -Dtest=MoneyTest`
Expected: BUILD SUCCESS, 27 tests.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/com/example/bankaccount/domain/Money.java src/test/java/com/example/bankaccount/domain/MoneyTest.java
git commit -m "feat: add money amount rules"
```


---

### Task 3: Esquema y soporte de integración

**Files:**
- Create: `src/main/resources/db/migration/V1__create_account_and_movement.sql`
- Create: `src/test/java/com/example/bankaccount/support/PostgresContainerConfig.java`
- Create: `src/test/java/com/example/bankaccount/support/IntegrationTest.java`
- Test: `src/test/java/com/example/bankaccount/SchemaIT.java`

**Interfaces:**
- Consumes: `pom.xml`
- Consumes: `BankAccountApplication`
- Produces: `IntegrationTest` — anotación para los tests con PostgreSQL real
- Produces: `src/main/resources/db/migration/V1__create_account_and_movement.sql`

Las dos clases de `support` son código de test: se crean en el paso 1, antes que `SchemaIT`.

`src/test/java/com/example/bankaccount/support/PostgresContainerConfig.java`:

```java
package com.example.bankaccount.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;

@TestConfiguration(proxyBeanMethods = false)
public class PostgresContainerConfig {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer("postgres:18-alpine");
    }
}
```

`src/test/java/com/example/bankaccount/support/IntegrationTest.java`:

```java
package com.example.bankaccount.support;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;

/** Arranca la aplicación completa contra un PostgreSQL real. Los tests acaban en IT. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresContainerConfig.class)
public @interface IntegrationTest {
}
```


- [ ] **Step 1: Escribir el soporte de Testcontainers y el test**

`src/test/java/com/example/bankaccount/SchemaIT.java`:

```java
package com.example.bankaccount;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.bankaccount.support.IntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

@IntegrationTest
class SchemaIT {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void acceptsValidRows() {
        UUID account = insertAccount("PEN", "10.00");

        insertMovement(account, "DEPOSIT", "10.00", "10.00", null);
        insertMovement(account, "TRANSFER_OUT", "5.00", "5.00", UUID.randomUUID());

        assertThat(jdbc.queryForObject("select count(*) from movement where account_id = ?",
                Integer.class, account)).isEqualTo(2);
    }

    @ParameterizedTest
    @CsvSource({"EUR,0.00", "PEN,-0.01"})
    void rejectsInvalidAccounts(String currency, String balance) {
        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .isThrownBy(() -> insertAccount(currency, balance));
    }

    @ParameterizedTest
    @CsvSource({
            "OTHER,1.00,1.00,false",
            "DEPOSIT,0.00,1.00,false",
            "WITHDRAWAL,1.00,-0.01,false",
            "DEPOSIT,1.00,1.00,true",
            "WITHDRAWAL,1.00,1.00,true",
            "TRANSFER_IN,1.00,1.00,false",
            "TRANSFER_OUT,1.00,1.00,false"})
    void rejectsInvalidMovements(String type, String amount, String balanceAfter, boolean withTransfer) {
        UUID account = insertAccount("USD", "0.00");
        UUID transferId = withTransfer ? UUID.randomUUID() : null;

        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .isThrownBy(() -> insertMovement(account, type, amount, balanceAfter, transferId));
    }

    @Test
    void rejectsMovementsOfUnknownAccounts() {
        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .isThrownBy(() -> insertMovement(UUID.randomUUID(), "DEPOSIT", "1.00", "1.00", null));
    }

    private UUID insertAccount(String currency, String balance) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into account (id, account_number, holder_name, currency, balance, created_at)
                values (?, lpad(nextval('account_number_seq')::text, 14, '0'), 'Ana', ?, ?::numeric, now())
                """, id, currency, balance);
        return id;
    }

    private void insertMovement(UUID account, String type, String amount, String balanceAfter, UUID transferId) {
        jdbc.update("""
                insert into movement (account_id, type, amount, balance_after, transfer_id, created_at)
                values (?, ?, ?::numeric, ?::numeric, ?, now())
                """, account, type, amount, balanceAfter, transferId);
    }
}
```

- [ ] **Step 2: Comprobar que falla**

Run: `./mvnw -B verify -Dit.test=SchemaIT`
Expected: FAIL, `relation "account" does not exist` (o la secuencia `account_number_seq`).

- [ ] **Step 3: Implementar**

`src/main/resources/db/migration/V1__create_account_and_movement.sql`:

```sql
CREATE SEQUENCE account_number_seq START WITH 1 MAXVALUE 99999999999999;

CREATE TABLE account (
    id             UUID           PRIMARY KEY,
    account_number VARCHAR(14)    NOT NULL UNIQUE,
    holder_name    VARCHAR(120)   NOT NULL,
    currency       VARCHAR(3)     NOT NULL CHECK (currency IN ('PEN', 'USD')),
    balance        NUMERIC(19, 2) NOT NULL CHECK (balance >= 0),
    created_at     TIMESTAMPTZ    NOT NULL
);

CREATE TABLE movement (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    account_id    UUID           NOT NULL REFERENCES account (id),
    type          VARCHAR(20)    NOT NULL
        CHECK (type IN ('DEPOSIT', 'WITHDRAWAL', 'TRANSFER_IN', 'TRANSFER_OUT')),
    amount        NUMERIC(19, 2) NOT NULL CHECK (amount > 0),
    balance_after NUMERIC(19, 2) NOT NULL CHECK (balance_after >= 0),
    transfer_id   UUID,
    created_at    TIMESTAMPTZ    NOT NULL,
    CHECK ((type IN ('TRANSFER_IN', 'TRANSFER_OUT')) = (transfer_id IS NOT NULL))
);

CREATE INDEX movement_account_history_idx ON movement (account_id, id DESC);
```

- [ ] **Step 4: Comprobar que pasa**

Run: `./mvnw -B verify -Dit.test=SchemaIT`
Expected: BUILD SUCCESS, 11 tests.

- [ ] **Step 5: Commit**

```bash
git add src/main/resources/db/migration/V1__create_account_and_movement.sql src/test/java/com/example/bankaccount/support/PostgresContainerConfig.java src/test/java/com/example/bankaccount/support/IntegrationTest.java src/test/java/com/example/bankaccount/SchemaIT.java
git commit -m "feat: add database schema"
```


---

### Task 4: Dominio y persistencia

**Files:**
- Create: `src/main/java/com/example/bankaccount/domain/Currency.java`
- Create: `src/main/java/com/example/bankaccount/domain/MovementType.java`
- Create: `src/main/java/com/example/bankaccount/domain/AccountNotFoundException.java`
- Create: `src/main/java/com/example/bankaccount/domain/BusinessRuleException.java`
- Create: `src/main/java/com/example/bankaccount/domain/Movement.java`
- Create: `src/main/java/com/example/bankaccount/domain/Account.java`
- Create: `src/main/java/com/example/bankaccount/domain/AccountRepository.java`
- Create: `src/main/java/com/example/bankaccount/domain/MovementRepository.java`
- Test: `src/test/java/com/example/bankaccount/domain/AccountTest.java`
- Test: `src/test/java/com/example/bankaccount/domain/PersistenceIT.java`

**Interfaces:**
- Consumes: `Money`
- Consumes: `IntegrationTest`
- Consumes: `src/main/resources/db/migration/V1__create_account_and_movement.sql`
- Produces: `Currency`
- Produces: `MovementType`
- Produces: `AccountNotFoundException`
- Produces: `BusinessRuleException` — con el enum anidado Rule y el método rule()
- Produces: `Movement`
- Produces: `Account` — deposit, withdraw, transferOut y transferIn devuelven el movimiento que hay que guardar
- Produces: `AccountRepository` — findByIdForUpdate(UUID) y nextAccountNumber()
- Produces: `MovementRepository` — findByAccountIdOrderByIdDesc(UUID, Pageable)

- [ ] **Step 1: Escribir los tests**

`src/test/java/com/example/bankaccount/domain/AccountTest.java`:

```java
package com.example.bankaccount.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.example.bankaccount.domain.BusinessRuleException.Rule;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AccountTest {

    private static final Instant NOW = Instant.parse("2026-12-27T15:04:05Z");

    private final Account account = new Account(42, "Ana Pérez", Currency.PEN, NOW);

    @Test
    void opensWithZeroBalanceAndPaddedNumber() {
        assertThat(account.getBalance()).isEqualTo("0.00");
        assertThat(account.getAccountNumber()).isEqualTo("00000000000042");
    }

    @Test
    void everyOperationUpdatesTheBalanceAndReturnsItsMovement() {
        UUID transferId = UUID.randomUUID();

        assertMovement(account.deposit(new BigDecimal("100"), NOW),
                MovementType.DEPOSIT, "100.00", "100.00", null);
        assertMovement(account.withdraw(new BigDecimal("30.5"), NOW),
                MovementType.WITHDRAWAL, "30.50", "69.50", null);
        assertMovement(account.transferOut(new BigDecimal("9.50"), transferId, NOW),
                MovementType.TRANSFER_OUT, "9.50", "60.00", transferId);
        assertMovement(account.transferIn(new BigDecimal("1.00"), transferId, NOW),
                MovementType.TRANSFER_IN, "1.00", "61.00", transferId);
        assertThat(account.getBalance()).isEqualTo("61.00");
    }

    @Test
    void allowsWithdrawingTheWholeBalance() {
        account.deposit(new BigDecimal("10.00"), NOW);

        account.withdraw(new BigDecimal("10.00"), NOW);

        assertThat(account.getBalance()).isEqualTo("0.00");
    }

    @Test
    void rejectsDebitsAboveTheBalanceWithoutChangingIt() {
        account.deposit(new BigDecimal("10.00"), NOW);

        assertThatExceptionOfType(BusinessRuleException.class)
                .isThrownBy(() -> account.withdraw(new BigDecimal("10.01"), NOW))
                .satisfies(e -> assertThat(e.rule()).isEqualTo(Rule.INSUFFICIENT_FUNDS));
        assertThatExceptionOfType(BusinessRuleException.class)
                .isThrownBy(() -> account.transferOut(new BigDecimal("10.01"), UUID.randomUUID(), NOW));
        assertThat(account.getBalance()).isEqualTo("10.00");
    }

    @Test
    void rejectsInvalidAmounts() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> account.deposit(new BigDecimal("0.001"), NOW));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> account.withdraw(new BigDecimal("-1"), NOW));
    }

    private static void assertMovement(Movement movement, MovementType type, String amount,
            String balanceAfter, UUID transferId) {
        assertThat(movement.getType()).isEqualTo(type);
        assertThat(movement.getAmount()).isEqualTo(amount);
        assertThat(movement.getBalanceAfter()).isEqualTo(balanceAfter);
        assertThat(movement.getTransferId()).isEqualTo(transferId);
        assertThat(movement.getCreatedAt()).isEqualTo(NOW);
    }
}
```

`src/test/java/com/example/bankaccount/domain/PersistenceIT.java`:

```java
package com.example.bankaccount.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bankaccount.support.IntegrationTest;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

@IntegrationTest
@Transactional
class PersistenceIT {

    private static final Instant NOW = Instant.parse("2026-12-27T15:04:05Z");

    @Autowired
    AccountRepository accounts;

    @Autowired
    MovementRepository movements;

    @Test
    void storesAccountsWithConsecutiveNumbers() {
        long first = accounts.nextAccountNumber();
        long second = accounts.nextAccountNumber();
        Account saved = accounts.saveAndFlush(new Account(second, "Ana", Currency.USD, NOW));

        assertThat(second).isEqualTo(first + 1);
        assertThat(accounts.findByIdForUpdate(saved.getId())).contains(saved);
    }

    @Test
    void returnsMovementsNewestFirst() {
        Account account = accounts.save(new Account(accounts.nextAccountNumber(), "Ana", Currency.PEN, NOW));
        Movement oldest = movements.save(account.deposit(new BigDecimal("10"), NOW));
        Movement newest = movements.save(account.withdraw(new BigDecimal("4"), NOW));

        assertThat(movements.findByAccountIdOrderByIdDesc(account.getId(), PageRequest.of(0, 10)))
                .containsExactly(newest, oldest);
    }
}
```

- [ ] **Step 2: Comprobar que falla**

Run: `./mvnw -B test-compile`
Expected: FAIL, no compila porque `Account` no existe.

- [ ] **Step 3: Implementar**

`src/main/java/com/example/bankaccount/domain/Currency.java`:

```java
package com.example.bankaccount.domain;

public enum Currency {
    PEN,
    USD
}
```

`src/main/java/com/example/bankaccount/domain/MovementType.java`:

```java
package com.example.bankaccount.domain;

public enum MovementType {
    DEPOSIT,
    WITHDRAWAL,
    TRANSFER_IN,
    TRANSFER_OUT
}
```

`src/main/java/com/example/bankaccount/domain/AccountNotFoundException.java`:

```java
package com.example.bankaccount.domain;

import java.util.UUID;

public class AccountNotFoundException extends RuntimeException {

    public AccountNotFoundException(UUID accountId) {
        super("No existe la cuenta " + accountId);
    }
}
```

`src/main/java/com/example/bankaccount/domain/BusinessRuleException.java`:

```java
package com.example.bankaccount.domain;

/** Operación bien formada que incumple una regla de negocio. */
public class BusinessRuleException extends RuntimeException {

    public enum Rule {
        INSUFFICIENT_FUNDS("El saldo no alcanza para la operación"),
        CURRENCY_MISMATCH("Las cuentas tienen monedas distintas"),
        SAME_ACCOUNT_TRANSFER("El origen y el destino son la misma cuenta");

        private final String message;

        Rule(String message) {
            this.message = message;
        }
    }

    private final Rule rule;

    public BusinessRuleException(Rule rule) {
        super(rule.message);
        this.rule = rule;
    }

    public Rule rule() {
        return rule;
    }
}
```

`src/main/java/com/example/bankaccount/domain/Movement.java`:

```java
package com.example.bankaccount.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/** Registro inmutable de un cambio de saldo. Solo lo crea {@link Account}. */
@Entity
@Immutable
@Table(name = "movement")
public class Movement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "account_id", nullable = false)
    private UUID accountId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MovementType type;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(name = "balance_after", nullable = false, precision = 19, scale = 2)
    private BigDecimal balanceAfter;

    @Column(name = "transfer_id")
    private UUID transferId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Movement() {
    }

    Movement(UUID accountId, MovementType type, BigDecimal amount, BigDecimal balanceAfter,
            UUID transferId, Instant createdAt) {
        this.accountId = accountId;
        this.type = type;
        this.amount = amount;
        this.balanceAfter = balanceAfter;
        this.transferId = transferId;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public MovementType getType() {
        return type;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public BigDecimal getBalanceAfter() {
        return balanceAfter;
    }

    public UUID getTransferId() {
        return transferId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
```

`src/main/java/com/example/bankaccount/domain/Account.java`:

```java
package com.example.bankaccount.domain;

import com.example.bankaccount.domain.BusinessRuleException.Rule;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Cuenta bancaria. Todo cambio de saldo devuelve el movimiento que hay que guardar. */
@Entity
@Table(name = "account")
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "account_number", nullable = false, updatable = false, length = 14)
    private String accountNumber;

    @Column(name = "holder_name", nullable = false, length = 120)
    private String holderName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 3)
    private Currency currency;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal balance;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Account() {
    }

    public Account(long number, String holderName, Currency currency, Instant createdAt) {
        this.accountNumber = "%014d".formatted(number);
        this.holderName = holderName;
        this.currency = currency;
        this.balance = Money.ZERO;
        this.createdAt = createdAt;
    }

    public Movement deposit(BigDecimal amount, Instant at) {
        return credit(MovementType.DEPOSIT, amount, null, at);
    }

    public Movement withdraw(BigDecimal amount, Instant at) {
        return debit(MovementType.WITHDRAWAL, amount, null, at);
    }

    public Movement transferOut(BigDecimal amount, UUID transferId, Instant at) {
        return debit(MovementType.TRANSFER_OUT, amount, transferId, at);
    }

    public Movement transferIn(BigDecimal amount, UUID transferId, Instant at) {
        return credit(MovementType.TRANSFER_IN, amount, transferId, at);
    }

    private Movement credit(MovementType type, BigDecimal amount, UUID transferId, Instant at) {
        BigDecimal valid = Money.requireValid(amount);
        balance = balance.add(valid);
        return new Movement(id, type, valid, balance, transferId, at);
    }

    private Movement debit(MovementType type, BigDecimal amount, UUID transferId, Instant at) {
        BigDecimal valid = Money.requireValid(amount);
        if (balance.compareTo(valid) < 0) {
            throw new BusinessRuleException(Rule.INSUFFICIENT_FUNDS);
        }
        balance = balance.subtract(valid);
        return new Movement(id, type, valid, balance, transferId, at);
    }

    public UUID getId() {
        return id;
    }

    public String getAccountNumber() {
        return accountNumber;
    }

    public String getHolderName() {
        return holderName;
    }

    public Currency getCurrency() {
        return currency;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
```

`src/main/java/com/example/bankaccount/domain/AccountRepository.java`:

```java
package com.example.bankaccount.domain;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface AccountRepository extends JpaRepository<Account, UUID> {

    /** Lee la cuenta y bloquea su fila hasta que termine la transacción. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.id = :id")
    Optional<Account> findByIdForUpdate(UUID id);

    @Query(value = "select nextval('account_number_seq')", nativeQuery = true)
    long nextAccountNumber();
}
```

`src/main/java/com/example/bankaccount/domain/MovementRepository.java`:

```java
package com.example.bankaccount.domain;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MovementRepository extends JpaRepository<Movement, Long> {

    Page<Movement> findByAccountIdOrderByIdDesc(UUID accountId, Pageable pageable);
}
```

- [ ] **Step 4: Comprobar que pasa**

Run: `./mvnw -B verify -Dtest=AccountTest -Dit.test=PersistenceIT`
Expected: BUILD SUCCESS, 5 tests unitarios y 2 de integración.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/com/example/bankaccount/domain/Currency.java src/main/java/com/example/bankaccount/domain/MovementType.java src/main/java/com/example/bankaccount/domain/AccountNotFoundException.java src/main/java/com/example/bankaccount/domain/BusinessRuleException.java src/main/java/com/example/bankaccount/domain/Movement.java src/main/java/com/example/bankaccount/domain/Account.java src/main/java/com/example/bankaccount/domain/AccountRepository.java src/main/java/com/example/bankaccount/domain/MovementRepository.java src/test/java/com/example/bankaccount/domain/AccountTest.java src/test/java/com/example/bankaccount/domain/PersistenceIT.java
git commit -m "feat: add account domain and persistence"
```


---

### Task 5: Servicio de cuentas

**Files:**
- Create: `src/main/java/com/example/bankaccount/application/AccountService.java`
- Test: `src/test/java/com/example/bankaccount/application/AccountServiceIT.java`

**Interfaces:**
- Consumes: `Account`
- Consumes: `AccountRepository`
- Consumes: `MovementRepository`
- Consumes: `AccountNotFoundException`
- Consumes: `IntegrationTest`
- Produces: `AccountService` — open(String, Currency), get(UUID) y movements(UUID, int, int)

- [ ] **Step 1: Escribir el test**

`src/test/java/com/example/bankaccount/application/AccountServiceIT.java`:

```java
package com.example.bankaccount.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.bankaccount.domain.Account;
import com.example.bankaccount.domain.AccountNotFoundException;
import com.example.bankaccount.domain.Currency;
import com.example.bankaccount.support.IntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@IntegrationTest
class AccountServiceIT {

    @Autowired
    AccountService service;

    @Test
    void opensAnEmptyAccountAndReadsItBack() {
        Account opened = service.open("Ana Pérez", Currency.USD);

        Account found = service.get(opened.getId());

        assertThat(found.getAccountNumber()).matches("[0-9]{14}").isEqualTo(opened.getAccountNumber());
        assertThat(found.getHolderName()).isEqualTo("Ana Pérez");
        assertThat(found.getCurrency()).isEqualTo(Currency.USD);
        assertThat(found.getBalance()).isEqualTo("0.00");
        assertThat(found.getCreatedAt()).isEqualTo(opened.getCreatedAt());
        assertThat(service.movements(opened.getId(), 0, 20)).isEmpty();
    }

    @Test
    void rejectsUnknownAccounts() {
        UUID unknown = UUID.randomUUID();

        assertThatExceptionOfType(AccountNotFoundException.class).isThrownBy(() -> service.get(unknown));
        assertThatExceptionOfType(AccountNotFoundException.class)
                .isThrownBy(() -> service.movements(unknown, 0, 20));
    }
}
```

- [ ] **Step 2: Comprobar que falla**

Run: `./mvnw -B test-compile`
Expected: FAIL, no compila porque `AccountService` no existe.

- [ ] **Step 3: Implementar**

`src/main/java/com/example/bankaccount/application/AccountService.java`:

```java
package com.example.bankaccount.application;

import com.example.bankaccount.domain.Account;
import com.example.bankaccount.domain.AccountNotFoundException;
import com.example.bankaccount.domain.AccountRepository;
import com.example.bankaccount.domain.Currency;
import com.example.bankaccount.domain.Movement;
import com.example.bankaccount.domain.MovementRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {

    private final AccountRepository accounts;
    private final MovementRepository movements;

    public AccountService(AccountRepository accounts, MovementRepository movements) {
        this.accounts = accounts;
        this.movements = movements;
    }

    @Transactional
    public Account open(String holderName, Currency currency) {
        // PostgreSQL guarda microsegundos: sin truncar, la respuesta no coincidiría con lo guardado.
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        return accounts.save(new Account(accounts.nextAccountNumber(), holderName, currency, now));
    }

    @Transactional(readOnly = true)
    public Account get(UUID accountId) {
        return accounts.findById(accountId).orElseThrow(() -> new AccountNotFoundException(accountId));
    }

    @Transactional(readOnly = true)
    public Page<Movement> movements(UUID accountId, int page, int size) {
        if (!accounts.existsById(accountId)) {
            throw new AccountNotFoundException(accountId);
        }
        return movements.findByAccountIdOrderByIdDesc(accountId, PageRequest.of(page, size));
    }
}
```

- [ ] **Step 4: Comprobar que pasa**

Run: `./mvnw -B verify -Dit.test=AccountServiceIT`
Expected: BUILD SUCCESS, 2 tests.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/com/example/bankaccount/application/AccountService.java src/test/java/com/example/bankaccount/application/AccountServiceIT.java
git commit -m "feat: add account service"
```


---

### Task 6: Depósitos, retiros y transferencias

**Files:**
- Create: `src/main/java/com/example/bankaccount/application/Transfer.java`
- Create: `src/main/java/com/example/bankaccount/application/MoneyService.java`
- Test: `src/test/java/com/example/bankaccount/application/MoneyServiceIT.java`

**Interfaces:**
- Consumes: `Account`
- Consumes: `AccountRepository`
- Consumes: `MovementRepository`
- Consumes: `BusinessRuleException`
- Consumes: `AccountNotFoundException`
- Consumes: `IntegrationTest`
- Produces: `Transfer` — record con transferId, sourceAccountId, targetAccountId, amount, currency y createdAt
- Produces: `MoneyService` — deposit(UUID, BigDecimal), withdraw(UUID, BigDecimal) y transfer(UUID, UUID, BigDecimal)

El test cubre los cuatro casos obligatorios de la spec:

- Retiros simultáneos: `simultaneousWithdrawalsNeverOverdrawTheAccount`.
- Transferencias cruzadas: `crossedTransfersFinishWithoutDeadlockAndKeepTheTotal`.
- Todo o nada: `failedCreditLeavesNoTrace`, que fuerza el fallo del abono con un trigger temporal.
- Cuadre: `assertBalance` compara el saldo con la suma de los movimientos.

- [ ] **Step 1: Escribir el test**

`src/test/java/com/example/bankaccount/application/MoneyServiceIT.java`:

```java
package com.example.bankaccount.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.bankaccount.domain.Account;
import com.example.bankaccount.domain.AccountNotFoundException;
import com.example.bankaccount.domain.AccountRepository;
import com.example.bankaccount.domain.BusinessRuleException;
import com.example.bankaccount.domain.BusinessRuleException.Rule;
import com.example.bankaccount.domain.Currency;
import com.example.bankaccount.domain.Movement;
import com.example.bankaccount.domain.MovementRepository;
import com.example.bankaccount.domain.MovementType;
import com.example.bankaccount.support.IntegrationTest;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;

@IntegrationTest
class MoneyServiceIT {

    @Autowired
    MoneyService service;

    @Autowired
    AccountRepository accounts;

    @Autowired
    MovementRepository movements;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void depositsAndWithdraws() {
        UUID account = account(Currency.PEN, "0");

        Movement deposit = service.deposit(account, new BigDecimal("100"));
        Movement withdrawal = service.withdraw(account, new BigDecimal("30.50"));

        assertThat(deposit.getType()).isEqualTo(MovementType.DEPOSIT);
        assertThat(deposit.getBalanceAfter()).isEqualTo("100.00");
        assertThat(withdrawal.getType()).isEqualTo(MovementType.WITHDRAWAL);
        assertThat(withdrawal.getBalanceAfter()).isEqualTo("69.50");
        assertBalance(account, "69.50");
    }

    @Test
    void transfersBetweenAccountsWithLinkedMovements() {
        UUID source = account(Currency.PEN, "100");
        UUID target = account(Currency.PEN, "5");

        Transfer transfer = service.transfer(source, target, new BigDecimal("40"));

        assertThat(transfer.amount()).isEqualTo("40.00");
        assertThat(transfer.currency()).isEqualTo(Currency.PEN);
        assertBalance(source, "60.00");
        assertBalance(target, "45.00");
        assertThat(latest(source).getType()).isEqualTo(MovementType.TRANSFER_OUT);
        assertThat(latest(target).getType()).isEqualTo(MovementType.TRANSFER_IN);
        assertThat(latest(source).getTransferId()).isEqualTo(transfer.transferId());
        assertThat(latest(target).getTransferId()).isEqualTo(transfer.transferId());
    }

    @Test
    void checksTransferRulesInOrder() {
        UUID pen = account(Currency.PEN, "0");
        UUID usd = account(Currency.USD, "0");
        UUID otherPen = account(Currency.PEN, "0");
        UUID unknown = UUID.randomUUID();
        BigDecimal amount = new BigDecimal("1");

        assertRule(Rule.SAME_ACCOUNT_TRANSFER, () -> service.transfer(unknown, unknown, amount));
        assertThatExceptionOfType(AccountNotFoundException.class)
                .isThrownBy(() -> service.transfer(unknown, pen, amount));
        assertThatExceptionOfType(AccountNotFoundException.class)
                .isThrownBy(() -> service.transfer(pen, unknown, amount));
        assertRule(Rule.CURRENCY_MISMATCH, () -> service.transfer(pen, usd, amount));
        assertRule(Rule.INSUFFICIENT_FUNDS, () -> service.transfer(pen, otherPen, amount));
        assertThat(movements.findByAccountIdOrderByIdDesc(pen, PageRequest.of(0, 10))).isEmpty();
    }

    @Test
    void rejectsOperationsOnUnknownAccounts() {
        UUID unknown = UUID.randomUUID();

        assertThatExceptionOfType(AccountNotFoundException.class)
                .isThrownBy(() -> service.deposit(unknown, BigDecimal.ONE));
        assertThatExceptionOfType(AccountNotFoundException.class)
                .isThrownBy(() -> service.withdraw(unknown, BigDecimal.ONE));
    }

    @Test
    void simultaneousWithdrawalsNeverOverdrawTheAccount() throws Exception {
        UUID account = account(Currency.PEN, "100");
        List<Callable<Boolean>> tasks = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            tasks.add(() -> {
                try {
                    service.withdraw(account, new BigDecimal("20"));
                    return true;
                } catch (BusinessRuleException e) {
                    assertThat(e.rule()).isEqualTo(Rule.INSUFFICIENT_FUNDS);
                    return false;
                }
            });
        }

        List<Boolean> accepted = runTogether(tasks);

        assertThat(accepted).filteredOn(ok -> ok).hasSize(5);
        assertThat(accepted).filteredOn(ok -> !ok).hasSize(5);
        assertBalance(account, "0.00");
    }

    @Test
    void crossedTransfersFinishWithoutDeadlockAndKeepTheTotal() throws Exception {
        UUID one = account(Currency.USD, "1000");
        UUID two = account(Currency.USD, "1000");
        List<Callable<Boolean>> tasks = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            UUID source = i % 2 == 0 ? one : two;
            UUID target = i % 2 == 0 ? two : one;
            BigDecimal amount = new BigDecimal(i % 2 == 0 ? "3" : "2");
            tasks.add(() -> {
                for (int j = 0; j < 25; j++) {
                    service.transfer(source, target, amount);
                }
                return true;
            });
        }

        assertThat(runTogether(tasks)).containsOnly(true);

        // 4 tareas x 25 transferencias en cada sentido: salen 300 de "one" y entran 200.
        assertBalance(one, "900.00");
        assertBalance(two, "1100.00");
    }

    @Test
    void failedCreditLeavesNoTrace() {
        UUID source = account(Currency.PEN, "100");
        UUID target = account(Currency.PEN, "0");
        jdbc.execute("""
                create function reject_transfer_in() returns trigger language plpgsql as $$
                begin raise exception 'forced failure'; end $$;
                create trigger reject_transfer_in before insert on movement
                for each row when (new.type = 'TRANSFER_IN') execute function reject_transfer_in();
                """);
        try {
            assertThatExceptionOfType(DataAccessException.class)
                    .isThrownBy(() -> service.transfer(source, target, new BigDecimal("40")));
        } finally {
            jdbc.execute("drop trigger reject_transfer_in on movement; drop function reject_transfer_in()");
        }

        assertBalance(source, "100.00");
        assertBalance(target, "0.00");
        assertThat(latest(source).getType()).isEqualTo(MovementType.DEPOSIT);
        assertThat(movements.findByAccountIdOrderByIdDesc(target, PageRequest.of(0, 10))).isEmpty();
    }

    private UUID account(Currency currency, String initialDeposit) {
        UUID id = accounts.save(new Account(accounts.nextAccountNumber(), "Ana", currency, Instant.now())).getId();
        BigDecimal amount = new BigDecimal(initialDeposit);
        if (amount.signum() > 0) {
            service.deposit(id, amount);
        }
        return id;
    }

    private Movement latest(UUID accountId) {
        return movements.findByAccountIdOrderByIdDesc(accountId, PageRequest.of(0, 1)).getContent().getFirst();
    }

    /** Comprueba el saldo y que cuadre con las entradas menos las salidas. */
    private void assertBalance(UUID accountId, String expected) {
        assertThat(accounts.findById(accountId).orElseThrow().getBalance()).isEqualTo(expected);
        assertThat(jdbc.queryForObject("""
                select coalesce(sum(case when type in ('DEPOSIT', 'TRANSFER_IN') then amount else -amount end), 0)
                from movement where account_id = ?
                """, BigDecimal.class, accountId)).isEqualByComparingTo(expected);
    }

    private static void assertRule(Rule rule, Runnable operation) {
        assertThatExceptionOfType(BusinessRuleException.class)
                .isThrownBy(operation::run)
                .satisfies(e -> assertThat(e.rule()).isEqualTo(rule));
    }

    private static <T> List<T> runTogether(List<Callable<T>> tasks) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(tasks.size());
        try {
            List<Future<T>> futures = new ArrayList<>();
            for (Callable<T> task : tasks) {
                futures.add(executor.submit(() -> {
                    start.await();
                    return task.call();
                }));
            }
            start.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) {
                results.add(future.get(30, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            executor.shutdownNow();
        }
    }
}
```

- [ ] **Step 2: Comprobar que falla**

Run: `./mvnw -B test-compile`
Expected: FAIL, no compila porque `MoneyService` no existe.

- [ ] **Step 3: Implementar**

`src/main/java/com/example/bankaccount/application/Transfer.java`:

```java
package com.example.bankaccount.application;

import com.example.bankaccount.domain.Currency;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Resultado de una transferencia completada. */
public record Transfer(UUID transferId, UUID sourceAccountId, UUID targetAccountId,
        BigDecimal amount, Currency currency, Instant createdAt) {
}
```

`src/main/java/com/example/bankaccount/application/MoneyService.java`:

```java
package com.example.bankaccount.application;

import com.example.bankaccount.domain.Account;
import com.example.bankaccount.domain.AccountNotFoundException;
import com.example.bankaccount.domain.AccountRepository;
import com.example.bankaccount.domain.BusinessRuleException;
import com.example.bankaccount.domain.BusinessRuleException.Rule;
import com.example.bankaccount.domain.Movement;
import com.example.bankaccount.domain.MovementRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Operaciones que mueven dinero. Todas bloquean las cuentas antes de leer su saldo. */
@Service
public class MoneyService {

    private final AccountRepository accounts;
    private final MovementRepository movements;

    public MoneyService(AccountRepository accounts, MovementRepository movements) {
        this.accounts = accounts;
        this.movements = movements;
    }

    @Transactional
    public Movement deposit(UUID accountId, BigDecimal amount) {
        return movements.save(lock(accountId).deposit(amount, now()));
    }

    @Transactional
    public Movement withdraw(UUID accountId, BigDecimal amount) {
        return movements.save(lock(accountId).withdraw(amount, now()));
    }

    @Transactional
    public Transfer transfer(UUID sourceId, UUID targetId, BigDecimal amount) {
        if (sourceId.equals(targetId)) {
            throw new BusinessRuleException(Rule.SAME_ACCOUNT_TRANSFER);
        }
        // Siempre en el mismo orden: dos transferencias cruzadas no pueden interbloquearse.
        boolean sourceFirst = sourceId.compareTo(targetId) < 0;
        Account first = lock(sourceFirst ? sourceId : targetId);
        Account second = lock(sourceFirst ? targetId : sourceId);
        Account source = sourceFirst ? first : second;
        Account target = sourceFirst ? second : first;
        if (source.getCurrency() != target.getCurrency()) {
            throw new BusinessRuleException(Rule.CURRENCY_MISMATCH);
        }

        UUID transferId = UUID.randomUUID();
        Instant now = now();
        Movement out = movements.save(source.transferOut(amount, transferId, now));
        movements.save(target.transferIn(amount, transferId, now));
        return new Transfer(transferId, sourceId, targetId, out.getAmount(), source.getCurrency(), now);
    }

    private Account lock(UUID accountId) {
        return accounts.findByIdForUpdate(accountId)
                .orElseThrow(() -> new AccountNotFoundException(accountId));
    }

    private static Instant now() {
        // PostgreSQL guarda microsegundos: sin truncar, la respuesta no coincidiría con lo guardado.
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}
```

- [ ] **Step 4: Comprobar que pasa**

Run: `./mvnw -B verify -Dit.test=MoneyServiceIT`
Expected: BUILD SUCCESS, 7 tests.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/com/example/bankaccount/application/Transfer.java src/main/java/com/example/bankaccount/application/MoneyService.java src/test/java/com/example/bankaccount/application/MoneyServiceIT.java
git commit -m "feat: add money operations with row locking"
```


---

### Task 7: Errores de la API

**Files:**
- Create: `src/main/java/com/example/bankaccount/web/ApiExceptionHandler.java`
- Test: `src/test/java/com/example/bankaccount/web/ApiExceptionHandlerTest.java`

**Interfaces:**
- Consumes: `AccountNotFoundException`
- Consumes: `BusinessRuleException`
- Produces: `ApiExceptionHandler`

- [ ] **Step 1: Escribir el test**

`src/test/java/com/example/bankaccount/web/ApiExceptionHandlerTest.java`:

```java
package com.example.bankaccount.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.bankaccount.domain.AccountNotFoundException;
import com.example.bankaccount.domain.BusinessRuleException;
import com.example.bankaccount.domain.BusinessRuleException.Rule;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@WebMvcTest(ApiExceptionHandlerTest.FailingController.class)
@Import(ApiExceptionHandlerTest.FailingController.class)
class ApiExceptionHandlerTest {

    @Autowired
    MockMvc mvc;

    @RestController
    static class FailingController {

        record Body(@NotNull(message = "Es obligatorio") String name) {
        }

        @GetMapping("/failing/not-found/{id}")
        void notFound(@PathVariable UUID id) {
            throw new AccountNotFoundException(id);
        }

        @GetMapping("/failing/rule/{rule}")
        void rule(@PathVariable Rule rule) {
            throw new BusinessRuleException(rule);
        }

        @GetMapping("/failing/unexpected")
        void unexpected() {
            throw new IllegalStateException("secret");
        }

        @GetMapping("/failing/param")
        void param(@RequestParam @Min(value = 1, message = "Debe ser 1 o más") int size) {
        }

        @PostMapping("/failing/body")
        void body(@Valid @RequestBody Body body) {
        }
    }

    @Test
    void mapsUnknownAccountsTo404() throws Exception {
        UUID id = UUID.randomUUID();
        mvc.perform(get("/failing/not-found/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"))
                .andExpect(jsonPath("$.detail").value(containsString(id.toString())));
    }

    @ParameterizedTest
    @EnumSource(Rule.class)
    void mapsBusinessRulesTo422(Rule rule) throws Exception {
        mvc.perform(get("/failing/rule/{rule}", rule))
                .andExpect(status().is(422))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value(rule.name()));
    }

    @Test
    void hidesTheDetailsOfUnexpectedErrors() throws Exception {
        mvc.perform(get("/failing/unexpected"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(content().string(not(containsString("secret"))));
    }

    @Test
    void reportsInvalidBodyFields() throws Exception {
        mvc.perform(post("/failing/body").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value("name"))
                .andExpect(jsonPath("$.errors[0].message").value("Es obligatorio"));
    }

    @Test
    void reportsMalformedJson() throws Exception {
        mvc.perform(post("/failing/body").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors").doesNotExist());
    }

    @Test
    void reportsInvalidParameters() throws Exception {
        mvc.perform(get("/failing/param").param("size", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value("size"))
                .andExpect(jsonPath("$.errors[0].message").value("Debe ser 1 o más"));
        mvc.perform(get("/failing/not-found/not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value("id"));
    }

    @Test
    void keepsStandardHttpErrorsWithoutCode() throws Exception {
        mvc.perform(get("/unknown"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").doesNotExist());
        mvc.perform(delete("/failing/unexpected"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").doesNotExist());
        mvc.perform(post("/failing/body").contentType(MediaType.TEXT_PLAIN).content("x"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").doesNotExist());
    }
}
```

- [ ] **Step 2: Comprobar que falla**

Run: `./mvnw -B test -Dtest=ApiExceptionHandlerTest`
Expected: FAIL, los errores llegan sin `code` o la excepción sale sin traducir.

- [ ] **Step 3: Implementar**

`src/main/java/com/example/bankaccount/web/ApiExceptionHandler.java`:

```java
package com.example.bankaccount.web;

import com.example.bankaccount.domain.AccountNotFoundException;
import com.example.bankaccount.domain.BusinessRuleException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Traduce los errores a application/problem+json con un campo "code" estable. */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    record FieldProblem(String field, String message) {
    }

    @ExceptionHandler
    ProblemDetail handleNotFound(AccountNotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", e.getMessage());
    }

    @ExceptionHandler
    ProblemDetail handleBusinessRule(BusinessRuleException e) {
        return problem(HttpStatus.UNPROCESSABLE_CONTENT, e.rule().name(), e.getMessage());
    }

    @ExceptionHandler
    ProblemDetail handleUnexpected(Exception e) {
        log.error("Error inesperado", e);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "Error interno");
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException e,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return validationError(e.getBindingResult().getFieldErrors().stream()
                .map(error -> new FieldProblem(error.getField(), error.getDefaultMessage()))
                .toList());
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException e,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return validationError(e.getParameterValidationResults().stream()
                .flatMap(result -> result.getResolvableErrors().stream()
                        .map(error -> new FieldProblem(result.getMethodParameter().getParameterName(),
                                error.getDefaultMessage())))
                .toList());
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException e,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return validationError(List.of());
    }

    @Override
    protected ResponseEntity<Object> handleTypeMismatch(TypeMismatchException e,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return validationError(List.of(new FieldProblem(e.getPropertyName(), "Formato no válido")));
    }

    private static ResponseEntity<Object> validationError(List<FieldProblem> errors) {
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "La petición no es válida");
        if (!errors.isEmpty()) {
            problem.setProperty("errors", errors);
        }
        return ResponseEntity.badRequest().body(problem);
    }

    private static ProblemDetail problem(HttpStatus status, String code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setProperty("code", code);
        return problem;
    }
}
```

- [ ] **Step 4: Comprobar que pasa**

Run: `./mvnw -B test -Dtest=ApiExceptionHandlerTest`
Expected: BUILD SUCCESS, 9 tests. El log muestra un `IllegalStateException: secret` esperado.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/com/example/bankaccount/web/ApiExceptionHandler.java src/test/java/com/example/bankaccount/web/ApiExceptionHandlerTest.java
git commit -m "feat: add problem+json error handling"
```


---

### Task 8: Endpoints de cuentas

**Files:**
- Create: `src/main/java/com/example/bankaccount/web/OpenAccountRequest.java`
- Create: `src/main/java/com/example/bankaccount/web/AccountResponse.java`
- Create: `src/main/java/com/example/bankaccount/web/AccountController.java`
- Test: `src/test/java/com/example/bankaccount/web/AccountControllerTest.java`

**Interfaces:**
- Consumes: `AccountService`
- Consumes: `ApiExceptionHandler`
- Consumes: `Account`
- Consumes: `Money`
- Produces: `AccountController`

- [ ] **Step 1: Escribir el test**

`src/test/java/com/example/bankaccount/web/AccountControllerTest.java`:

```java
package com.example.bankaccount.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.bankaccount.application.AccountService;
import com.example.bankaccount.domain.Account;
import com.example.bankaccount.domain.AccountNotFoundException;
import com.example.bankaccount.domain.Currency;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@WebMvcTest(AccountController.class)
class AccountControllerTest {

    private static final UUID ID = UUID.fromString("7b0c3c52-6a54-4a43-9f0e-0d6f0f3a1c11");

    private static final String ACCOUNT_JSON = """
            {
              "id": "7b0c3c52-6a54-4a43-9f0e-0d6f0f3a1c11",
              "accountNumber": "00000000000001",
              "holderName": "Ana Pérez",
              "currency": "PEN",
              "balance": "0.00",
              "createdAt": "2026-12-27T15:04:05Z"
            }
            """;

    @Autowired
    MockMvc mvc;

    @MockitoBean
    AccountService service;

    @Test
    void opensAccountsTrimmingTheHolderName() throws Exception {
        given(service.open("Ana Pérez", Currency.PEN)).willReturn(account());

        open("{\"holderName\": \"  Ana Pérez \", \"currency\": \"PEN\"}")
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/accounts/" + ID))
                .andExpect(content().json(ACCOUNT_JSON, JsonCompareMode.STRICT));
    }

    @Test
    void acceptsHolderNamesOf120Characters() throws Exception {
        String name = "a".repeat(120);
        given(service.open(name, Currency.USD)).willReturn(account());

        open("{\"holderName\": \"%s\", \"currency\": \"USD\"}".formatted(name)).andExpect(status().isCreated());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
            "{\"currency\": \"PEN\"}                          | holderName",
            "{\"holderName\": \"   \", \"currency\": \"PEN\"} | holderName",
            "{\"holderName\": \"Ana\"}                        | currency",
            "{\"holderName\": \"Ana\", \"currency\": \"EUR\"} | currency",
            "{\"holderName\": \"Ana\", \"currency\": \"pen\"} | currency"})
    void rejectsInvalidRequests(String body, String field) throws Exception {
        open(body).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value(field));
        verify(service, never()).open(any(), any());
    }

    @Test
    void rejectsHolderNamesOver120Characters() throws Exception {
        open("{\"holderName\": \"%s\", \"currency\": \"PEN\"}".formatted("a".repeat(121)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("holderName"));
    }

    @Test
    void returnsAccounts() throws Exception {
        given(service.get(ID)).willReturn(account());

        mvc.perform(get("/api/v1/accounts/{id}", ID))
                .andExpect(status().isOk())
                .andExpect(content().json(ACCOUNT_JSON, JsonCompareMode.STRICT));
    }

    @Test
    void rejectsUnknownAndMalformedIds() throws Exception {
        given(service.get(ID)).willThrow(new AccountNotFoundException(ID));

        mvc.perform(get("/api/v1/accounts/{id}", ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));
        mvc.perform(get("/api/v1/accounts/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    private ResultActions open(String body) throws Exception {
        return mvc.perform(post("/api/v1/accounts").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static Account account() {
        Account account = new Account(1, "Ana Pérez", Currency.PEN, Instant.parse("2026-12-27T15:04:05Z"));
        ReflectionTestUtils.setField(account, "id", ID);
        return account;
    }
}
```

- [ ] **Step 2: Comprobar que falla**

Run: `./mvnw -B test -Dtest=AccountControllerTest`
Expected: FAIL, no compila porque `AccountController` no existe.

- [ ] **Step 3: Implementar**

`src/main/java/com/example/bankaccount/web/OpenAccountRequest.java`:

```java
package com.example.bankaccount.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

record OpenAccountRequest(
        @NotBlank(message = "Es obligatorio")
        @Size(max = 120, message = "Admite 120 caracteres como máximo")
        String holderName,

        @NotNull(message = "Es obligatoria")
        @Pattern(regexp = "PEN|USD", message = "Debe ser PEN o USD")
        String currency) {

    OpenAccountRequest {
        holderName = holderName == null ? null : holderName.strip();
    }
}
```

`src/main/java/com/example/bankaccount/web/AccountResponse.java`:

```java
package com.example.bankaccount.web;

import com.example.bankaccount.domain.Account;
import com.example.bankaccount.domain.Money;
import java.time.Instant;
import java.util.UUID;

record AccountResponse(UUID id, String accountNumber, String holderName, String currency,
        String balance, Instant createdAt) {

    static AccountResponse from(Account account) {
        return new AccountResponse(account.getId(), account.getAccountNumber(), account.getHolderName(),
                account.getCurrency().name(), Money.format(account.getBalance()), account.getCreatedAt());
    }
}
```

`src/main/java/com/example/bankaccount/web/AccountController.java`:

```java
package com.example.bankaccount.web;

import com.example.bankaccount.application.AccountService;
import com.example.bankaccount.domain.Currency;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/accounts")
class AccountController {

    private final AccountService service;

    AccountController(AccountService service) {
        this.service = service;
    }

    @PostMapping
    ResponseEntity<AccountResponse> open(@Valid @RequestBody OpenAccountRequest request) {
        AccountResponse account = AccountResponse.from(
                service.open(request.holderName(), Currency.valueOf(request.currency())));
        return ResponseEntity.created(URI.create("/api/v1/accounts/" + account.id())).body(account);
    }

    @GetMapping("/{id}")
    AccountResponse get(@PathVariable UUID id) {
        return AccountResponse.from(service.get(id));
    }
}
```

- [ ] **Step 4: Comprobar que pasa**

Run: `./mvnw -B test -Dtest=AccountControllerTest`
Expected: BUILD SUCCESS, 10 tests.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/com/example/bankaccount/web/OpenAccountRequest.java src/main/java/com/example/bankaccount/web/AccountResponse.java src/main/java/com/example/bankaccount/web/AccountController.java src/test/java/com/example/bankaccount/web/AccountControllerTest.java
git commit -m "feat: add account endpoints"
```


---

### Task 9: Endpoints de movimientos y transferencias

**Files:**
- Create: `src/main/java/com/example/bankaccount/web/TextOnlyDeserializer.java`
- Create: `src/main/java/com/example/bankaccount/web/AmountRequest.java`
- Create: `src/main/java/com/example/bankaccount/web/TransferRequest.java`
- Create: `src/main/java/com/example/bankaccount/web/MovementResponse.java`
- Create: `src/main/java/com/example/bankaccount/web/MovementPageResponse.java`
- Create: `src/main/java/com/example/bankaccount/web/TransferResponse.java`
- Create: `src/main/java/com/example/bankaccount/web/MovementController.java`
- Create: `src/main/java/com/example/bankaccount/web/TransferController.java`
- Test: `src/test/java/com/example/bankaccount/web/MoneyControllersTest.java`

**Interfaces:**
- Consumes: `MoneyService`
- Consumes: `Transfer`
- Consumes: `AccountService`
- Consumes: `ApiExceptionHandler`
- Consumes: `Money`
- Produces: `MovementController`
- Produces: `TransferController`

- [ ] **Step 1: Escribir el test**

`src/test/java/com/example/bankaccount/web/MoneyControllersTest.java`:

```java
package com.example.bankaccount.web;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.bankaccount.application.AccountService;
import com.example.bankaccount.application.MoneyService;
import com.example.bankaccount.application.Transfer;
import com.example.bankaccount.domain.Account;
import com.example.bankaccount.domain.AccountNotFoundException;
import com.example.bankaccount.domain.BusinessRuleException;
import com.example.bankaccount.domain.BusinessRuleException.Rule;
import com.example.bankaccount.domain.Currency;
import com.example.bankaccount.domain.Movement;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@WebMvcTest({MovementController.class, TransferController.class})
class MoneyControllersTest {

    private static final UUID SOURCE = UUID.fromString("7b0c3c52-6a54-4a43-9f0e-0d6f0f3a1c11");
    private static final UUID TARGET = UUID.fromString("e52f3a0c-4f55-4c0c-9b8e-3a7d6e1b9c33");
    private static final UUID TRANSFER = UUID.fromString("c1a4f7de-2f0b-4a53-8a55-5f1f6f0f7a22");
    private static final Instant NOW = Instant.parse("2026-12-27T15:04:05Z");

    private static final String MOVEMENT_JSON = """
            {
              "id": 1,
              "accountId": "7b0c3c52-6a54-4a43-9f0e-0d6f0f3a1c11",
              "type": "DEPOSIT",
              "amount": "150.00",
              "balanceAfter": "150.00",
              "transferId": null,
              "createdAt": "2026-12-27T15:04:05Z"
            }
            """;

    @Autowired
    MockMvc mvc;

    @MockitoBean
    MoneyService money;

    @MockitoBean
    AccountService accounts;

    @Test
    void deposits() throws Exception {
        given(money.deposit(SOURCE, new BigDecimal("150.00"))).willReturn(movement());

        send("/api/v1/accounts/" + SOURCE + "/deposits", "{\"amount\": \"150\"}")
                .andExpect(status().isCreated())
                .andExpect(content().json(MOVEMENT_JSON, JsonCompareMode.STRICT));
    }

    @Test
    void withdraws() throws Exception {
        given(money.withdraw(SOURCE, new BigDecimal("150.50"))).willReturn(movement());

        send("/api/v1/accounts/" + SOURCE + "/withdrawals", "{\"amount\": \"150.5\"}")
                .andExpect(status().isCreated());
    }

    @Test
    void transfers() throws Exception {
        given(money.transfer(SOURCE, TARGET, new BigDecimal("50.00"))).willReturn(
                new Transfer(TRANSFER, SOURCE, TARGET, new BigDecimal("50.00"), Currency.PEN, NOW));

        transfer("\"50.00\"")
                .andExpect(status().isCreated())
                .andExpect(content().json("""
                        {
                          "transferId": "c1a4f7de-2f0b-4a53-8a55-5f1f6f0f7a22",
                          "sourceAccountId": "7b0c3c52-6a54-4a43-9f0e-0d6f0f3a1c11",
                          "targetAccountId": "e52f3a0c-4f55-4c0c-9b8e-3a7d6e1b9c33",
                          "amount": "50.00",
                          "currency": "PEN",
                          "createdAt": "2026-12-27T15:04:05Z"
                        }
                        """, JsonCompareMode.STRICT));
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "150", "150.5", "true", "\"\"", "\"0\"", "\"-1\"", "\"1.234\"",
            "\"1e3\"", "\"1000000000000\""})
    void rejectsInvalidAmountsEverywhere(String amount) throws Exception {
        String body = "{\"amount\": " + amount + "}";
        expectValidationError(send("/api/v1/accounts/" + SOURCE + "/deposits", body));
        expectValidationError(send("/api/v1/accounts/" + SOURCE + "/withdrawals", body));
        expectValidationError(transfer(amount));
        verifyNoInteractions(money);
    }

    @Test
    void rejectsTransfersWithMissingOrMalformedAccounts() throws Exception {
        expectValidationError(send("/api/v1/transfers",
                "{\"targetAccountId\": \"" + TARGET + "\", \"amount\": \"1\"}"))
                .andExpect(jsonPath("$.errors[0].field").value("sourceAccountId"));
        expectValidationError(send("/api/v1/transfers",
                "{\"sourceAccountId\": \"" + SOURCE + "\", \"amount\": \"1\"}"))
                .andExpect(jsonPath("$.errors[0].field").value("targetAccountId"));
        expectValidationError(send("/api/v1/transfers",
                "{\"sourceAccountId\": \"abc\", \"targetAccountId\": \"" + TARGET + "\", \"amount\": \"1\"}"));
    }

    @ParameterizedTest
    @EnumSource(Rule.class)
    void reportsBusinessRules(Rule rule) throws Exception {
        given(money.transfer(SOURCE, TARGET, new BigDecimal("1.00"))).willThrow(new BusinessRuleException(rule));

        transfer("\"1\"").andExpect(status().is(422)).andExpect(jsonPath("$.code").value(rule.name()));
    }

    @Test
    void returnsMovementPagesWithDefaults() throws Exception {
        given(accounts.movements(SOURCE, 0, 20))
                .willReturn(new PageImpl<>(List.of(movement()), PageRequest.of(0, 20), 1));

        mvc.perform(get("/api/v1/accounts/{id}/movements", SOURCE))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"items": [%s], "page": 0, "size": 20, "totalItems": 1, "totalPages": 1}
                        """.formatted(MOVEMENT_JSON), JsonCompareMode.STRICT));
    }

    @ParameterizedTest
    @CsvSource({"-1,20,page", "1000001,20,page", "x,20,page", "0,0,size", "0,101,size"})
    void rejectsInvalidPagination(String page, String size, String field) throws Exception {
        expectValidationError(mvc.perform(get("/api/v1/accounts/{id}/movements", SOURCE)
                .param("page", page).param("size", size)))
                .andExpect(jsonPath("$.errors[0].field").value(field));
        verifyNoInteractions(accounts);
    }

    @Test
    void reportsUnknownAccounts() throws Exception {
        given(accounts.movements(SOURCE, 0, 100)).willThrow(new AccountNotFoundException(SOURCE));

        mvc.perform(get("/api/v1/accounts/{id}/movements", SOURCE).param("size", "100"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));
    }

    private ResultActions transfer(String amount) throws Exception {
        return send("/api/v1/transfers", """
                {"sourceAccountId": "%s", "targetAccountId": "%s", "amount": %s}
                """.formatted(SOURCE, TARGET, amount));
    }

    private ResultActions send(String path, String body) throws Exception {
        return mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static ResultActions expectValidationError(ResultActions result) throws Exception {
        return result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    private static Movement movement() {
        Account account = new Account(1, "Ana Pérez", Currency.PEN, NOW);
        ReflectionTestUtils.setField(account, "id", SOURCE);
        Movement movement = account.deposit(new BigDecimal("150"), NOW);
        ReflectionTestUtils.setField(movement, "id", 1L);
        return movement;
    }
}
```

- [ ] **Step 2: Comprobar que falla**

Run: `./mvnw -B test -Dtest=MoneyControllersTest`
Expected: FAIL, no compila porque `MovementController` no existe.

- [ ] **Step 3: Implementar**

`src/main/java/com/example/bankaccount/web/TextOnlyDeserializer.java`:

```java
package com.example.bankaccount.web;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

/** Acepta solo texto JSON. Jackson convertiría un número en texto sin avisar. */
class TextOnlyDeserializer extends ValueDeserializer<String> {

    @Override
    public String deserialize(JsonParser parser, DeserializationContext context) {
        if (!parser.hasToken(JsonToken.VALUE_STRING)) {
            return (String) context.handleUnexpectedToken(String.class, parser);
        }
        return parser.getString();
    }
}
```

`src/main/java/com/example/bankaccount/web/AmountRequest.java`:

```java
package com.example.bankaccount.web;

import com.example.bankaccount.domain.Money;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import tools.jackson.databind.annotation.JsonDeserialize;

record AmountRequest(
        @NotNull(message = "Es obligatorio")
        @Pattern(regexp = Money.PATTERN,
                message = "Debe ser mayor que 0, con 12 enteros y 2 decimales como máximo")
        @JsonDeserialize(using = TextOnlyDeserializer.class)
        String amount) {
}
```

`src/main/java/com/example/bankaccount/web/TransferRequest.java`:

```java
package com.example.bankaccount.web;

import com.example.bankaccount.domain.Money;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.UUID;
import tools.jackson.databind.annotation.JsonDeserialize;

record TransferRequest(
        @NotNull(message = "Es obligatoria")
        UUID sourceAccountId,

        @NotNull(message = "Es obligatoria")
        UUID targetAccountId,

        @NotNull(message = "Es obligatorio")
        @Pattern(regexp = Money.PATTERN,
                message = "Debe ser mayor que 0, con 12 enteros y 2 decimales como máximo")
        @JsonDeserialize(using = TextOnlyDeserializer.class)
        String amount) {
}
```

`src/main/java/com/example/bankaccount/web/MovementResponse.java`:

```java
package com.example.bankaccount.web;

import com.example.bankaccount.domain.Money;
import com.example.bankaccount.domain.Movement;
import java.time.Instant;
import java.util.UUID;

record MovementResponse(Long id, UUID accountId, String type, String amount, String balanceAfter,
        UUID transferId, Instant createdAt) {

    static MovementResponse from(Movement movement) {
        return new MovementResponse(movement.getId(), movement.getAccountId(), movement.getType().name(),
                Money.format(movement.getAmount()), Money.format(movement.getBalanceAfter()),
                movement.getTransferId(), movement.getCreatedAt());
    }
}
```

`src/main/java/com/example/bankaccount/web/MovementPageResponse.java`:

```java
package com.example.bankaccount.web;

import com.example.bankaccount.domain.Movement;
import java.util.List;
import org.springframework.data.domain.Page;

record MovementPageResponse(List<MovementResponse> items, int page, int size, long totalItems, int totalPages) {

    static MovementPageResponse from(Page<Movement> page) {
        return new MovementPageResponse(page.map(MovementResponse::from).getContent(),
                page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }
}
```

`src/main/java/com/example/bankaccount/web/TransferResponse.java`:

```java
package com.example.bankaccount.web;

import com.example.bankaccount.application.Transfer;
import com.example.bankaccount.domain.Money;
import java.time.Instant;
import java.util.UUID;

record TransferResponse(UUID transferId, UUID sourceAccountId, UUID targetAccountId, String amount,
        String currency, Instant createdAt) {

    static TransferResponse from(Transfer transfer) {
        return new TransferResponse(transfer.transferId(), transfer.sourceAccountId(), transfer.targetAccountId(),
                Money.format(transfer.amount()), transfer.currency().name(), transfer.createdAt());
    }
}
```

`src/main/java/com/example/bankaccount/web/MovementController.java`:

```java
package com.example.bankaccount.web;

import com.example.bankaccount.application.AccountService;
import com.example.bankaccount.application.MoneyService;
import com.example.bankaccount.domain.Money;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/accounts/{id}")
class MovementController {

    private final MoneyService money;
    private final AccountService accounts;

    MovementController(MoneyService money, AccountService accounts) {
        this.money = money;
        this.accounts = accounts;
    }

    @PostMapping("/deposits")
    @ResponseStatus(HttpStatus.CREATED)
    MovementResponse deposit(@PathVariable UUID id, @Valid @RequestBody AmountRequest request) {
        return MovementResponse.from(money.deposit(id, Money.parse(request.amount())));
    }

    @PostMapping("/withdrawals")
    @ResponseStatus(HttpStatus.CREATED)
    MovementResponse withdraw(@PathVariable UUID id, @Valid @RequestBody AmountRequest request) {
        return MovementResponse.from(money.withdraw(id, Money.parse(request.amount())));
    }

    // El tope de page evita que el desplazamiento (page * size) desborde un int.
    @GetMapping("/movements")
    MovementPageResponse movements(@PathVariable UUID id,
            @RequestParam(defaultValue = "0")
            @Min(value = 0, message = "Debe ser 0 o más")
            @Max(value = 1_000_000, message = "Debe ser 1000000 o menos") int page,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "Debe estar entre 1 y 100")
            @Max(value = 100, message = "Debe estar entre 1 y 100") int size) {
        return MovementPageResponse.from(accounts.movements(id, page, size));
    }
}
```

`src/main/java/com/example/bankaccount/web/TransferController.java`:

```java
package com.example.bankaccount.web;

import com.example.bankaccount.application.MoneyService;
import com.example.bankaccount.domain.Money;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/transfers")
class TransferController {

    private final MoneyService money;

    TransferController(MoneyService money) {
        this.money = money;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    TransferResponse transfer(@Valid @RequestBody TransferRequest request) {
        return TransferResponse.from(money.transfer(request.sourceAccountId(), request.targetAccountId(),
                Money.parse(request.amount())));
    }
}
```

- [ ] **Step 4: Comprobar que pasa**

Run: `./mvnw -B test -Dtest=MoneyControllersTest`
Expected: BUILD SUCCESS, 24 tests.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/com/example/bankaccount/web/TextOnlyDeserializer.java src/main/java/com/example/bankaccount/web/AmountRequest.java src/main/java/com/example/bankaccount/web/TransferRequest.java src/main/java/com/example/bankaccount/web/MovementResponse.java src/main/java/com/example/bankaccount/web/MovementPageResponse.java src/main/java/com/example/bankaccount/web/TransferResponse.java src/main/java/com/example/bankaccount/web/MovementController.java src/main/java/com/example/bankaccount/web/TransferController.java src/test/java/com/example/bankaccount/web/MoneyControllersTest.java
git commit -m "feat: add movement and transfer endpoints"
```


---

### Task 10: Flujo completo

**Files:**
- Test: `src/test/java/com/example/bankaccount/BankAccountApiIT.java`

**Interfaces:**
- Consumes: `AccountController`
- Consumes: `MovementController`
- Consumes: `TransferController`
- Consumes: `IntegrationTest`
- Produces: `BankAccountApiIT`

Comprueba piezas que ya existen, así que se espera que pase a la primera. Si falla, hay un defecto real: corregirlo en su clase, no relajar el test.

- [ ] **Step 1: Escribir el test**

`src/test/java/com/example/bankaccount/BankAccountApiIT.java`:

```java
package com.example.bankaccount;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.bankaccount.support.IntegrationTest;
import com.jayway.jsonpath.JsonPath;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@IntegrationTest
class BankAccountApiIT {

    @Autowired
    MockMvc mvc;

    @Test
    void completesTheDemoFlow() throws Exception {
        String ana = open("Ana Pérez", "PEN");
        String luis = open("Luis Soto", "PEN");

        send("/api/v1/accounts/" + ana + "/deposits", "{\"amount\": \"150.00\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.balanceAfter").value("150.00"));
        send("/api/v1/accounts/" + ana + "/withdrawals", "{\"amount\": \"30.00\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.balanceAfter").value("120.00"));
        transfer(ana, luis, "50.00").andExpect(status().isCreated());

        expectBalance(ana, "70.00");
        expectBalance(luis, "50.00");
        mvc.perform(get("/api/v1/accounts/{id}/movements", ana).param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].type").value("TRANSFER_OUT"))
                .andExpect(jsonPath("$.items[1].type").value("WITHDRAWAL"))
                .andExpect(jsonPath("$.totalItems").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));
        mvc.perform(get("/api/v1/accounts/{id}/movements", ana).param("size", "2").param("page", "1"))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].type").value("DEPOSIT"));
    }

    @Test
    void rejectedOperationsChangeNothing() throws Exception {
        String pen = open("Ana Pérez", "PEN");
        String usd = open("Ana Pérez", "USD");
        String otherPen = open("Luis Soto", "PEN");

        expectRule(transfer(pen, pen, "1"), "SAME_ACCOUNT_TRANSFER");
        expectRule(transfer(pen, usd, "1"), "CURRENCY_MISMATCH");
        expectRule(transfer(pen, otherPen, "1"), "INSUFFICIENT_FUNDS");
        expectRule(send("/api/v1/accounts/" + pen + "/withdrawals", "{\"amount\": \"1\"}"), "INSUFFICIENT_FUNDS");

        expectBalance(pen, "0.00");
        mvc.perform(get("/api/v1/accounts/{id}/movements", pen))
                .andExpect(jsonPath("$.totalItems").value(0));
    }

    @Test
    void publishesTheApiDocumentation() throws Exception {
        String docs = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(JsonPath.<Map<String, Object>>read(docs, "$.paths")).containsOnlyKeys(
                "/api/v1/accounts", "/api/v1/accounts/{id}", "/api/v1/accounts/{id}/deposits",
                "/api/v1/accounts/{id}/withdrawals", "/api/v1/accounts/{id}/movements", "/api/v1/transfers");
        mvc.perform(get("/swagger-ui.html")).andExpect(status().is3xxRedirection());
    }

    private String open(String holderName, String currency) throws Exception {
        String account = send("/api/v1/accounts",
                "{\"holderName\": \"%s\", \"currency\": \"%s\"}".formatted(holderName, currency))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(account, "$.id");
    }

    private ResultActions transfer(String source, String target, String amount) throws Exception {
        return send("/api/v1/transfers", """
                {"sourceAccountId": "%s", "targetAccountId": "%s", "amount": "%s"}
                """.formatted(source, target, amount));
    }

    private ResultActions send(String path, String body) throws Exception {
        return mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private void expectBalance(String id, String balance) throws Exception {
        mvc.perform(get("/api/v1/accounts/{id}", id)).andExpect(jsonPath("$.balance").value(balance));
    }

    private static void expectRule(ResultActions result, String code) throws Exception {
        result.andExpect(status().is(422)).andExpect(jsonPath("$.code").value(code));
    }
}
```

- [ ] **Step 2: Ejecutarlo**

Run: `./mvnw -B verify -Dit.test=BankAccountApiIT`
Expected: BUILD SUCCESS, 3 tests.

- [ ] **Step 3: Ejecutar toda la verificación**

Run: `./mvnw -B verify`
Expected: BUILD SUCCESS, 75 tests unitarios y web, y 25 de integración.

- [ ] **Step 4: Commit**

```bash
git add src/test/java/com/example/bankaccount/BankAccountApiIT.java
git commit -m "test: cover the full API flow"
```

---

### Task 11: README

**Files:**
- Create: `README.md`

**Interfaces:**
- Consumes: `AccountController`
- Consumes: `MovementController`
- Consumes: `TransferController`
- Produces: None

- [ ] **Step 1: Escribir el README**

`README.md`:

````markdown
# API de cuenta bancaria

API REST de demostración: abre cuentas, deposita, retira, transfiere entre
cuentas de la misma moneda y consulta los movimientos. No incluye autenticación.

## Requisitos

- JDK 21 o posterior
- Docker en marcha (PostgreSQL en local y tests de integración)

## Arranque

```bash
docker compose up -d --wait
./mvnw spring-boot:run
```

- API: `http://localhost:8080/api/v1`
- Swagger UI: `http://localhost:8080/swagger-ui.html`

Para usar otra base de datos, define `DB_URL`, `DB_USERNAME` y `DB_PASSWORD`.
`docker compose down` detiene PostgreSQL; con `-v` también borra los datos.

## Tests

```bash
./mvnw test      # unitarios y web, sin Docker
./mvnw verify    # todos; necesita Docker
```

## Recorrido con curl

```bash
API=http://localhost:8080/api/v1
post() { curl -sS -H 'Content-Type: application/json' -d "$2" "$API$1"; }
id_of() { sed -E 's/.*"id":"([^"]+)".*/\1/'; }

# Abrir dos cuentas en soles
ANA=$(post /accounts '{"holderName":"Ana Pérez","currency":"PEN"}' | id_of)
LUIS=$(post /accounts '{"holderName":"Luis Soto","currency":"PEN"}' | id_of)

# Depositar, retirar y transferir
post "/accounts/$ANA/deposits" '{"amount":"150.00"}'; echo
post "/accounts/$ANA/withdrawals" '{"amount":"30.00"}'; echo
post /transfers "{\"sourceAccountId\":\"$ANA\",\"targetAccountId\":\"$LUIS\",\"amount\":\"50.00\"}"; echo

# Saldo de Ana (70.00) y su historial
curl -sS "$API/accounts/$ANA"; echo
curl -sS "$API/accounts/$ANA/movements?page=0&size=20"; echo

# Error de negocio: 422 INSUFFICIENT_FUNDS
post "/accounts/$ANA/withdrawals" '{"amount":"1000.00"}'; echo
```

## Reglas principales

- Los importes se envían como texto (`"150.00"`), con 12 enteros y 2 decimales
  como máximo. Nunca se redondean.
- El saldo no puede quedar negativo, tampoco con operaciones simultáneas.
- Los errores usan `application/problem+json` con un campo `code` estable.

## Límite conocido

Si un cliente reintenta un `POST` tras un corte de red, la operación puede
duplicarse. La mejora prevista es una cabecera `Idempotency-Key`.
````

- [ ] **Step 2: Comprobar el recorrido**

Seguir las secciones de arranque y del recorrido con curl. Los puertos 5432 y 8080 deben estar libres; si alguno está ocupado, reportarlo en lugar de detener procesos ajenos.
Expected: Ana termina con `"balance":"70.00"` y 3 movimientos, el último retiro devuelve `INSUFFICIENT_FUNDS` y `http://localhost:8080/swagger-ui.html` carga.

- [ ] **Step 3: Detener lo que se arrancó**

Detener la aplicación y ejecutar `docker compose down`.

- [ ] **Step 4: Commit**

```bash
git add README.md
git commit -m "docs: add README with setup and walkthrough"
```
