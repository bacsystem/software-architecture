# Emisión de tarjetas Implementation Plan

> **For agentic workers:** execute this plan with the
> parallel-plan-executor Workflow (cys:run / the /cys:run-plan command).
> Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Emitir una tarjeta de débito por cuenta y poder consultarla, bloquearla, desbloquearla y cancelarla, sin guardar nunca su número completo.

**Architecture:** Se añade una entidad `Card` a las capas actuales, con `CardService` y `CardController`. El número se genera al azar, se devuelve una sola vez y se guarda solo su huella HMAC. Un bloqueo de la cuenta y un índice único parcial garantizan una tarjeta vigente por cuenta.

**Tech Stack:** Java 21, Spring Boot 4.2.1, Maven, PostgreSQL 18, Flyway, JUnit, MockMvc, Testcontainers. Sin dependencias nuevas.

**Spec:** `docs/cys/specs/2026-12-27-emision-tarjetas-design.md`

## Global Constraints

- Java `release` 21; Maven Enforcer ya comprueba el JDK en `pom.xml`. No se añaden dependencias.
- `domain` no depende de `application` ni de `web`; `application` no depende de `web`.
- `V1__create_account_and_movement.sql` no se modifica.
- Número: 16 dígitos, prefijo `999999`, 9 dígitos de `SecureRandom` y dígito de control Luhn.
- El número completo solo aparece en la respuesta de emisión: no se guarda ni se registra en logs. Sin CVV ni PIN.
- Huella: HMAC-SHA256 en hexadecimal minúscula, con la clave de `CARD_FINGERPRINT_KEY`; si está vacía, la aplicación no arranca.
- Vencimiento: último día del mes, 5 años después de la emisión en UTC.
- Estados: `ACTIVE`, `BLOCKED` (ambos vigentes) y `CANCELLED` (definitivo). Repetir una acción ya aplicada responde `200` sin cambios.
- Errores nuevos: `404 CARD_NOT_FOUND`, `422 ACTIVE_CARD_EXISTS`, `422 CARD_CANCELLED`, en `application/problem+json`.
- Tests `*Test`: sin Docker, con `./mvnw test`. Tests `*IT`: Testcontainers, con `./mvnw verify`; Docker debe estar en marcha.
- Si Docker no responde, la tarea se reporta como BLOCKED; no se sustituye PostgreSQL ni se omiten los tests.
- No detener ni borrar contenedores, volúmenes ni procesos ajenos. El usuario puede tener la demo abierta con el proyecto de Compose `bank-account-api`, en los puertos 55432 y 8080; `postgres-dev` ocupa el 5432.
- El plan fija firmas, reglas y tests; el cuerpo lo escribe quien implementa. Si una indicación contiene un defecto, se corrige y se explica en el informe, sin debilitar los tests.
- Código en inglés; mensajes al usuario y documentación en español. Commits en inglés, Conventional Commits.

## Dependencias

```
1 ─┬─ 4 ─┐
   ├─ 5 ─┴─ 6 ── 7 ─┬─ 8
2 ─┤                └─ 9
3 ─┘
```

La tarea 4 depende de 1; la 5, de 1, 2 y 3; la 6, de 3, 4 y 5; la 7, de 1, 3, 5 y 6; la 8 y la 9, de 7.

---

### Task 1: Número de tarjeta

**Files:**
- Create: `src/main/java/com/example/bankaccount/domain/CardNumber.java`
- Test: `src/test/java/com/example/bankaccount/domain/CardNumberTest.java`

**Interfaces:**
- Consumes: None
- Produces: `CardNumber` — value(), random(RandomGenerator), lastFour() y mask(String)

- [ ] **Step 1: Escribir los tests**

`src/test/java/com/example/bankaccount/domain/CardNumberTest.java`:

```java
package com.example.bankaccount.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.security.SecureRandom;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class CardNumberTest {

    // Los dos últimos son números de prueba públicos: comprueban Luhn con valores externos.
    @ParameterizedTest
    @ValueSource(strings = {"9999991234567893", "4111111111111111", "5555555555554444"})
    void acceptsNumbersWithAValidCheckDigit(String value) {
        assertThatCode(() -> new CardNumber(value)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "9999991234567890", "999999123456789", "99999912345678930", "999999123456789a"})
    void rejectsInvalidNumbers(String value) {
        assertThatIllegalArgumentException().isThrownBy(() -> new CardNumber(value));
    }

    @RepeatedTest(20)
    void generatesValidNumbersWithTheFictitiousPrefix() {
        CardNumber number = CardNumber.random(new SecureRandom());

        assertThat(number.value()).matches("999999[0-9]{10}");
    }

    @Test
    void masksTheNumber() {
        CardNumber number = new CardNumber("9999991234567893");

        assertThat(number.lastFour()).isEqualTo("7893");
        assertThat(number).hasToString("**** **** **** 7893");
    }
}
```

- [ ] **Step 2: Comprobar que fallan**

Run: `./mvnw -B test-compile`
Expected: FAIL, no compila porque `CardNumber` no existe.

- [ ] **Step 3: Implementar**

`src/main/java/com/example/bankaccount/domain/CardNumber.java`:

```java
public record CardNumber(String value)
public static CardNumber random(RandomGenerator random)
public String lastFour()
public static String mask(String lastFour)
```

- El constructor exige 16 dígitos ASCII y un dígito de control Luhn correcto; si no, `IllegalArgumentException`. El mensaje no incluye el valor recibido.
- `random` une el prefijo `999999`, 9 dígitos aleatorios (con ceros a la izquierda) y el dígito de control.
- `mask("7893")` devuelve `**** **** **** 7893`, y `toString()` devuelve el número enmascarado, nunca el completo.

- [ ] **Step 4: Comprobar que pasan**

Run: `./mvnw -B test -Dtest=CardNumberTest`
Expected: BUILD SUCCESS, 30 tests.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/com/example/bankaccount/domain/CardNumber.java src/test/java/com/example/bankaccount/domain/CardNumberTest.java
git commit -m "feat: add card number generation"
```

---

### Task 2: Tabla de tarjetas

**Files:**
- Create: `src/main/resources/db/migration/V2__create_card.sql`
- Test: `src/test/java/com/example/bankaccount/CardSchemaIT.java`

**Interfaces:**
- Consumes: None
- Produces: `src/main/resources/db/migration/V2__create_card.sql`

`-Dtest=MoneyTest` solo limita los tests unitarios, para que la comprobación sea rápida.

- [ ] **Step 1: Escribir los tests**

`src/test/java/com/example/bankaccount/CardSchemaIT.java`:

```java
package com.example.bankaccount;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.bankaccount.support.IntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

@IntegrationTest
class CardSchemaIT {

    @Autowired
    JdbcTemplate jdbc;

    private UUID account;

    @BeforeEach
    void createAccount() {
        account = insertAccount();
    }

    @ParameterizedTest
    @ValueSource(strings = {"ACTIVE", "BLOCKED"})
    void allowsOneOpenCardPerAccount(String status) {
        insertCard(account, "CANCELLED", "1234", fingerprint());
        insertCard(account, "CANCELLED", "1234", fingerprint());
        insertCard(account, status, "1234", fingerprint());

        assertThat(jdbc.queryForObject("select count(*) from card where account_id = ?", Integer.class, account))
                .isEqualTo(3);
        assertRejected(account, "ACTIVE", "1234", fingerprint());
        assertRejected(account, "BLOCKED", "1234", fingerprint());
    }

    @Test
    void rejectsRepeatedFingerprintsAcrossAccounts() {
        String fingerprint = fingerprint();
        insertCard(account, "ACTIVE", "1234", fingerprint);

        assertRejected(insertAccount(), "ACTIVE", "1234", fingerprint);
    }

    @ParameterizedTest
    @CsvSource({"OTHER,1234", "ACTIVE,123", "ACTIVE,12a4"})
    void rejectsInvalidValues(String status, String lastFour) {
        assertRejected(account, status, lastFour, fingerprint());
    }

    @Test
    void rejectsCardsOfUnknownAccounts() {
        assertRejected(UUID.randomUUID(), "ACTIVE", "1234", fingerprint());
    }

    private void assertRejected(UUID accountId, String status, String lastFour, String fingerprint) {
        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .isThrownBy(() -> insertCard(accountId, status, lastFour, fingerprint));
    }

    private UUID insertAccount() {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into account (id, account_number, holder_name, currency, balance, created_at)
                values (?, lpad(nextval('account_number_seq')::text, 14, '0'), 'Ana', 'PEN', 0, now())
                """, id);
        return id;
    }

    private void insertCard(UUID accountId, String status, String lastFour, String fingerprint) {
        jdbc.update("""
                insert into card (id, account_id, holder_name, last_four, number_fingerprint,
                                  expires_on, status, created_at)
                values (gen_random_uuid(), ?, 'Ana', ?, ?, date '2031-12-31', ?, now())
                """, accountId, lastFour, fingerprint, status);
    }

    private static String fingerprint() {
        return UUID.randomUUID().toString();
    }
}
```

- [ ] **Step 2: Comprobar que fallan**

Run: `./mvnw -B verify -Dtest=MoneyTest -Dit.test=CardSchemaIT`
Expected: FAIL, `relation "card" does not exist`.

- [ ] **Step 3: Implementar**

`src/main/resources/db/migration/V2__create_card.sql`. Los nombres, tipos y restricciones son los de la spec:

```sql
CREATE TABLE card (
    id                 UUID         PRIMARY KEY,
    account_id         UUID         NOT NULL REFERENCES account (id),
    holder_name        VARCHAR(120) NOT NULL,
    last_four          VARCHAR(4)   NOT NULL CHECK (last_four ~ '^[0-9]{4}$'),
    number_fingerprint VARCHAR(64)  NOT NULL UNIQUE,
    expires_on         DATE         NOT NULL,
    status             VARCHAR(10)  NOT NULL CHECK (status IN ('ACTIVE', 'BLOCKED', 'CANCELLED')),
    created_at         TIMESTAMPTZ  NOT NULL
);

-- Una sola tarjeta vigente por cuenta.
CREATE UNIQUE INDEX card_one_open_per_account_idx ON card (account_id) WHERE status <> 'CANCELLED';

CREATE INDEX card_account_history_idx ON card (account_id, created_at DESC);
```

- [ ] **Step 4: Comprobar que pasan**

Run: `./mvnw -B verify -Dtest=MoneyTest -Dit.test=CardSchemaIT`
Expected: BUILD SUCCESS, 7 tests de integración.

- [ ] **Step 5: Commit**

```bash
git add src/main/resources/db/migration/V2__create_card.sql src/test/java/com/example/bankaccount/CardSchemaIT.java
git commit -m "feat: add card table"
```

---

### Task 3: Errores de tarjetas

**Files:**
- Create: `src/main/java/com/example/bankaccount/domain/CardNotFoundException.java`
- Modify: `src/main/java/com/example/bankaccount/domain/BusinessRuleException.java`
- Modify: `src/main/java/com/example/bankaccount/web/ApiExceptionHandler.java`
- Test: `src/test/java/com/example/bankaccount/web/ApiExceptionHandlerTest.java`

**Interfaces:**
- Consumes: None
- Produces: `CardNotFoundException`
- Produces: `ACTIVE_CARD_EXISTS`
- Produces: `CARD_CANCELLED`

- [ ] **Step 1: Escribir los tests**

En `src/test/java/com/example/bankaccount/web/ApiExceptionHandlerTest.java`, hacer estos reemplazos (cada texto aparece una sola vez):

1. Buscar:

```java
import com.example.bankaccount.domain.BusinessRuleException.Rule;
```

   Reemplazar por:

```java
import com.example.bankaccount.domain.BusinessRuleException.Rule;
import com.example.bankaccount.domain.CardNotFoundException;
```

2. Buscar:

```java
        @GetMapping("/failing/rule/{rule}")
```

   Reemplazar por:

```java
        @GetMapping("/failing/card-not-found/{id}")
        void cardNotFound(@PathVariable UUID id) {
            throw new CardNotFoundException(id);
        }

        @GetMapping("/failing/rule/{rule}")
```

3. Buscar:

```java
    @ParameterizedTest
    @EnumSource(Rule.class)
```

   Reemplazar por:

```java
    @Test
    void mapsUnknownCardsTo404() throws Exception {
        UUID id = UUID.randomUUID();
        mvc.perform(get("/failing/card-not-found/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("CARD_NOT_FOUND"))
                .andExpect(jsonPath("$.detail").value(containsString(id.toString())));
    }

    @ParameterizedTest
    @EnumSource(Rule.class)
```

- [ ] **Step 2: Comprobar que fallan**

Run: `./mvnw -B test-compile`
Expected: FAIL, no compila porque `CardNotFoundException` no existe.

- [ ] **Step 3: Implementar**

- `src/main/java/com/example/bankaccount/domain/CardNotFoundException.java`: `public CardNotFoundException(UUID cardId)`, `RuntimeException` con el mensaje `No existe la tarjeta <id>`, igual que `AccountNotFoundException`.
- `src/main/java/com/example/bankaccount/domain/BusinessRuleException.java`: dos valores nuevos en `Rule`:
  - `ACTIVE_CARD_EXISTS`: `La cuenta ya tiene una tarjeta vigente`
  - `CARD_CANCELLED`: `La tarjeta está cancelada`
- `src/main/java/com/example/bankaccount/web/ApiExceptionHandler.java`: `CardNotFoundException` responde `404` con `code` `CARD_NOT_FOUND`, siguiendo el método existente para `AccountNotFoundException`. Las reglas nuevas no necesitan cambios: el `code` sale del nombre de `Rule`.

- [ ] **Step 4: Comprobar que pasan**

Run: `./mvnw -B test`
Expected: BUILD SUCCESS, 85 tests. Los tests parametrizados con `Rule` cubren solos las dos reglas nuevas.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/com/example/bankaccount/domain/CardNotFoundException.java src/main/java/com/example/bankaccount/domain/BusinessRuleException.java src/main/java/com/example/bankaccount/web/ApiExceptionHandler.java src/test/java/com/example/bankaccount/web/ApiExceptionHandlerTest.java
git commit -m "feat: add card errors"
```

---

### Task 4: Huella del número

**Files:**
- Create: `src/main/java/com/example/bankaccount/application/CardFingerprint.java`
- Modify: `src/main/resources/application.yaml`
- Test: `src/test/java/com/example/bankaccount/application/CardFingerprintTest.java`

**Interfaces:**
- Consumes: `CardNumber`
- Produces: `CardFingerprint` — of(CardNumber)

- [ ] **Step 1: Escribir los tests**

`src/test/java/com/example/bankaccount/application/CardFingerprintTest.java`:

```java
package com.example.bankaccount.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.example.bankaccount.domain.CardNumber;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CardFingerprintTest {

    private static final CardNumber NUMBER = new CardNumber("9999991234567893");

    // Valor calculado con: printf 9999991234567893 | openssl dgst -sha256 -hmac test-key
    @Test
    void calculatesTheHmacInLowercaseHex() {
        assertThat(new CardFingerprint("test-key").of(NUMBER))
                .isEqualTo("2afd0646f4020c5c2e234dc391ca95feb50ef2885ec4ef57e60a6c1628435045");
    }

    @Test
    void dependsOnTheKey() {
        assertThat(new CardFingerprint("other-key").of(NUMBER))
                .isNotEqualTo(new CardFingerprint("test-key").of(NUMBER));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  "})
    void rejectsBlankKeys(String key) {
        assertThatIllegalArgumentException().isThrownBy(() -> new CardFingerprint(key));
    }
}
```

- [ ] **Step 2: Comprobar que fallan**

Run: `./mvnw -B test-compile`
Expected: FAIL, no compila porque `CardFingerprint` no existe.

- [ ] **Step 3: Implementar**

`src/main/java/com/example/bankaccount/application/CardFingerprint.java`, componente de Spring visible solo en su paquete:

```java
CardFingerprint(@Value("${cards.fingerprint-key}") String key)
String of(CardNumber number)
```

- HMAC-SHA256 del número con la clave en UTF-8, en hexadecimal minúscula. Solo con clases del JDK.
- Una clave en blanco lanza `IllegalArgumentException` con el mensaje `CARD_FINGERPRINT_KEY no puede estar vacía`, así que la aplicación no arranca.
- `of` se llama desde varios hilos a la vez y `Mac` no lo admite: crear una instancia por llamada.

En `src/main/resources/application.yaml`, añadir la propiedad, con un comentario que avise de que el valor es solo para la demo:

```yaml
cards:
  fingerprint-key: ${CARD_FINGERPRINT_KEY:demo-only-fingerprint-key}
```

- [ ] **Step 4: Comprobar que pasan**

Run: `./mvnw -B test -Dtest=CardFingerprintTest`
Expected: BUILD SUCCESS, 4 tests.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/com/example/bankaccount/application/CardFingerprint.java src/test/java/com/example/bankaccount/application/CardFingerprintTest.java src/main/resources/application.yaml
git commit -m "feat: add keyed card number fingerprint"
```

---

### Task 5: Entidad y ciclo de vida

**Files:**
- Create: `src/main/java/com/example/bankaccount/domain/CardStatus.java`
- Create: `src/main/java/com/example/bankaccount/domain/Card.java`
- Create: `src/main/java/com/example/bankaccount/domain/CardRepository.java`
- Test: `src/test/java/com/example/bankaccount/domain/CardTest.java`

**Interfaces:**
- Consumes: `CardNumber`
- Consumes: `CARD_CANCELLED`
- Consumes: `src/main/resources/db/migration/V2__create_card.sql`
- Produces: `Card` — block(), unblock() y cancel()
- Produces: `CardStatus`
- Produces: `CardRepository` — findByIdForUpdate, existsByAccountIdAndStatusNot, existsByNumberFingerprint y findByAccountIdOrderByCreatedAtDesc

`CardTest` recorre las nueve combinaciones de la tabla de estados de la spec: siete en `changesStatus` y dos en `cancelledCardsCannotBeBlockedOrUnblocked`.

- [ ] **Step 1: Escribir los tests**

`src/test/java/com/example/bankaccount/domain/CardTest.java`:

```java
package com.example.bankaccount.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.bankaccount.domain.BusinessRuleException.Rule;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CardTest {

    private static final CardNumber NUMBER = new CardNumber("9999991234567893");

    @Test
    void startsActiveWithTheHolderOfTheAccount() {
        Card card = issuedAt("2026-12-27T15:04:05Z");

        assertThat(card.getStatus()).isEqualTo(CardStatus.ACTIVE);
        assertThat(card.getHolderName()).isEqualTo("Ana Pérez");
        assertThat(card.getLastFour()).isEqualTo("7893");
        assertThat(card.getNumberFingerprint()).isEqualTo("fingerprint");
    }

    // La segunda fila es 31 de enero en Lima, pero ya 1 de febrero en UTC.
    @ParameterizedTest
    @CsvSource({
            "2026-12-27T15:04:05Z,2031-12-31",
            "2027-02-01T03:00:00Z,2032-02-29",
            "2028-02-29T12:00:00Z,2033-02-28"})
    void expiresAtTheEndOfTheMonthFiveYearsLaterInUtc(String issuedAt, LocalDate expected) {
        assertThat(issuedAt(issuedAt).getExpiresOn()).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({
            "ACTIVE,block,BLOCKED",
            "ACTIVE,unblock,ACTIVE",
            "ACTIVE,cancel,CANCELLED",
            "BLOCKED,block,BLOCKED",
            "BLOCKED,unblock,ACTIVE",
            "BLOCKED,cancel,CANCELLED",
            "CANCELLED,cancel,CANCELLED"})
    void changesStatus(CardStatus from, String action, CardStatus expected) {
        Card card = withStatus(from);

        apply(card, action);

        assertThat(card.getStatus()).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"block", "unblock"})
    void cancelledCardsCannotBeBlockedOrUnblocked(String action) {
        Card card = withStatus(CardStatus.CANCELLED);

        assertThatExceptionOfType(BusinessRuleException.class)
                .isThrownBy(() -> apply(card, action))
                .satisfies(e -> assertThat(e.rule()).isEqualTo(Rule.CARD_CANCELLED));
        assertThat(card.getStatus()).isEqualTo(CardStatus.CANCELLED);
    }

    private static void apply(Card card, String action) {
        switch (action) {
            case "block" -> card.block();
            case "unblock" -> card.unblock();
            case "cancel" -> card.cancel();
            default -> throw new IllegalArgumentException(action);
        }
    }

    private static Card withStatus(CardStatus status) {
        Card card = issuedAt("2026-12-27T15:04:05Z");
        switch (status) {
            case ACTIVE -> { }
            case BLOCKED -> card.block();
            case CANCELLED -> card.cancel();
        }
        return card;
    }

    private static Card issuedAt(String instant) {
        Instant at = Instant.parse(instant);
        return new Card(new Account(1, "Ana Pérez", Currency.PEN, at), NUMBER, "fingerprint", at);
    }
}
```

- [ ] **Step 2: Comprobar que fallan**

Run: `./mvnw -B test-compile`
Expected: FAIL, no compila porque `Card` no existe.

- [ ] **Step 3: Implementar**

`src/main/java/com/example/bankaccount/domain/CardStatus.java`: enum `ACTIVE`, `BLOCKED`, `CANCELLED`.

`src/main/java/com/example/bankaccount/domain/Card.java`, entidad de la tabla `card` con las mismas convenciones que `Account` (id `GenerationType.UUID`, enum como texto, getters y sin setters; solo `status` se puede actualizar):

```java
public Card(Account account, CardNumber number, String numberFingerprint, Instant createdAt)
public void block()
public void unblock()
public void cancel()
```

- Guarda el id y el titular de la cuenta, los 4 últimos dígitos y la huella. No guarda el `CardNumber`.
- `expiresOn` (`LocalDate`): último día del mes, 5 años después de `createdAt` en UTC.
- Nace `ACTIVE`. `block` y `unblock` sobre una tarjeta `CANCELLED` lanzan `BusinessRuleException(Rule.CARD_CANCELLED)`; `cancel` nunca falla.

`src/main/java/com/example/bankaccount/domain/CardRepository.java`, `JpaRepository<Card, UUID>`:

```java
Optional<Card> findByIdForUpdate(UUID id)   // PESSIMISTIC_WRITE, como en AccountRepository
boolean existsByAccountIdAndStatusNot(UUID accountId, CardStatus status)
boolean existsByNumberFingerprint(String numberFingerprint)
List<Card> findByAccountIdOrderByCreatedAtDesc(UUID accountId)
```

- [ ] **Step 4: Comprobar que pasan**

Run: `./mvnw -B verify -Dtest=CardTest -Dit.test=CardSchemaIT`
Expected: BUILD SUCCESS, 13 tests unitarios y 7 de integración. Al arrancar, Hibernate valida además que la entidad coincide con la tabla.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/com/example/bankaccount/domain/CardStatus.java src/main/java/com/example/bankaccount/domain/Card.java src/main/java/com/example/bankaccount/domain/CardRepository.java src/test/java/com/example/bankaccount/domain/CardTest.java
git commit -m "feat: add card entity and lifecycle"
```

---

### Task 6: Servicio de tarjetas

**Files:**
- Create: `src/main/java/com/example/bankaccount/application/IssuedCard.java`
- Create: `src/main/java/com/example/bankaccount/application/CardService.java`
- Test: `src/test/java/com/example/bankaccount/application/CardServiceTest.java`
- Test: `src/test/java/com/example/bankaccount/application/CardServiceIT.java`

**Interfaces:**
- Consumes: `Card`
- Consumes: `CardStatus`
- Consumes: `CardRepository`
- Consumes: `CardFingerprint`
- Consumes: `CardNotFoundException`
- Consumes: `ACTIVE_CARD_EXISTS`
- Produces: `IssuedCard` — record con card y number
- Produces: `CardService` — issue(UUID), get(UUID), list(UUID), block(UUID), unblock(UUID) y cancel(UUID)

- [ ] **Step 1: Escribir los tests**

`src/test/java/com/example/bankaccount/application/CardServiceTest.java`:

```java
package com.example.bankaccount.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import com.example.bankaccount.domain.Account;
import com.example.bankaccount.domain.AccountRepository;
import com.example.bankaccount.domain.Card;
import com.example.bankaccount.domain.CardRepository;
import com.example.bankaccount.domain.Currency;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CardServiceTest {

    @Test
    void generatesAnotherNumberWhenTheFingerprintAlreadyExists() {
        UUID accountId = UUID.randomUUID();
        AccountRepository accounts = mock();
        CardRepository cards = mock();
        CardFingerprint fingerprint = mock();
        given(accounts.findByIdForUpdate(accountId))
                .willReturn(Optional.of(new Account(1, "Ana", Currency.PEN, Instant.now())));
        given(fingerprint.of(any())).willReturn("repeated", "new");
        given(cards.existsByNumberFingerprint("repeated")).willReturn(true);
        given(cards.save(any(Card.class))).will(returnsFirstArg());

        IssuedCard issued = new CardService(accounts, cards, fingerprint).issue(accountId);

        assertThat(issued.card().getNumberFingerprint()).isEqualTo("new");
        assertThat(issued.card().getLastFour()).isEqualTo(issued.number().lastFour());
    }
}
```

`src/test/java/com/example/bankaccount/application/CardServiceIT.java`:

```java
package com.example.bankaccount.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.bankaccount.domain.AccountNotFoundException;
import com.example.bankaccount.domain.BusinessRuleException;
import com.example.bankaccount.domain.BusinessRuleException.Rule;
import com.example.bankaccount.domain.Card;
import com.example.bankaccount.domain.CardNotFoundException;
import com.example.bankaccount.domain.CardStatus;
import com.example.bankaccount.domain.Currency;
import com.example.bankaccount.support.IntegrationTest;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

@IntegrationTest
class CardServiceIT {

    @Autowired
    CardService service;

    @Autowired
    AccountService accounts;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void issuesACardAndReadsItBack() {
        UUID account = account();

        IssuedCard issued = service.issue(account);

        Card found = service.get(issued.card().getId());
        assertThat(found.getAccountId()).isEqualTo(account);
        assertThat(found.getHolderName()).isEqualTo("Ana Pérez");
        assertThat(found.getLastFour()).isEqualTo(issued.number().lastFour());
        assertThat(found.getStatus()).isEqualTo(CardStatus.ACTIVE);
        assertThat(found.getExpiresOn()).isEqualTo(issued.card().getExpiresOn());
        assertThat(found.getCreatedAt()).isEqualTo(issued.card().getCreatedAt());
    }

    @Test
    void neverStoresTheFullNumber() {
        IssuedCard issued = service.issue(account());

        String row = jdbc.queryForObject("select c::text from card c where id = ?", String.class,
                issued.card().getId());

        assertThat(row).contains(issued.number().lastFour()).doesNotContain(issued.number().value());
    }

    @Test
    void changesAreStored() {
        UUID card = service.issue(account()).card().getId();

        assertThat(service.block(card).getStatus()).isEqualTo(CardStatus.BLOCKED);
        assertThat(service.get(card).getStatus()).isEqualTo(CardStatus.BLOCKED);
        assertThat(service.unblock(card).getStatus()).isEqualTo(CardStatus.ACTIVE);
        assertThat(service.get(card).getStatus()).isEqualTo(CardStatus.ACTIVE);
        assertThat(service.cancel(card).getStatus()).isEqualTo(CardStatus.CANCELLED);
        assertThat(service.get(card).getStatus()).isEqualTo(CardStatus.CANCELLED);
    }

    @Test
    void replacesACardOnlyAfterCancellingIt() {
        UUID account = account();
        UUID first = service.issue(account).card().getId();

        assertActiveCardExists(account);
        service.block(first);
        assertActiveCardExists(account);
        service.cancel(first);
        UUID second = service.issue(account).card().getId();

        assertThat(service.list(account)).extracting(Card::getId).containsExactly(second, first);
    }

    @Test
    void simultaneousIssuesCreateASingleCard() throws Exception {
        UUID account = account();
        CountDownLatch start = new CountDownLatch(1);
        List<Boolean> issued = new ArrayList<>();
        ExecutorService executor = Executors.newFixedThreadPool(10);
        try {
            List<Future<Boolean>> futures = new ArrayList<>();
            for (int i = 0; i < 10; i++) {
                futures.add(executor.submit(() -> {
                    start.await();
                    try {
                        service.issue(account);
                        return true;
                    } catch (BusinessRuleException e) {
                        assertThat(e.rule()).isEqualTo(Rule.ACTIVE_CARD_EXISTS);
                        return false;
                    }
                }));
            }
            start.countDown();
            for (Future<Boolean> future : futures) {
                issued.add(future.get(30, TimeUnit.SECONDS));
            }
        } finally {
            executor.shutdownNow();
        }

        assertThat(issued).filteredOn(ok -> ok).hasSize(1);
        assertThat(issued).filteredOn(ok -> !ok).hasSize(9);
        assertThat(service.list(account)).hasSize(1);
    }

    @Test
    void rejectsUnknownAccountsAndCards() {
        UUID unknown = UUID.randomUUID();

        assertThatExceptionOfType(AccountNotFoundException.class).isThrownBy(() -> service.issue(unknown));
        assertThatExceptionOfType(AccountNotFoundException.class).isThrownBy(() -> service.list(unknown));
        assertThatExceptionOfType(CardNotFoundException.class).isThrownBy(() -> service.get(unknown));
        assertThatExceptionOfType(CardNotFoundException.class).isThrownBy(() -> service.block(unknown));
        assertThatExceptionOfType(CardNotFoundException.class).isThrownBy(() -> service.unblock(unknown));
        assertThatExceptionOfType(CardNotFoundException.class).isThrownBy(() -> service.cancel(unknown));
    }

    private UUID account() {
        return accounts.open("Ana Pérez", Currency.PEN).getId();
    }

    private void assertActiveCardExists(UUID account) {
        assertThatExceptionOfType(BusinessRuleException.class)
                .isThrownBy(() -> service.issue(account))
                .satisfies(e -> assertThat(e.rule()).isEqualTo(Rule.ACTIVE_CARD_EXISTS));
    }
}
```

- [ ] **Step 2: Comprobar que fallan**

Run: `./mvnw -B test-compile`
Expected: FAIL, no compila porque `CardService` no existe.

- [ ] **Step 3: Implementar**

`src/main/java/com/example/bankaccount/application/IssuedCard.java`: `public record IssuedCard(Card card, CardNumber number)`.

`src/main/java/com/example/bankaccount/application/CardService.java`, clase pública con constructor visible en el paquete:

```java
CardService(AccountRepository accounts, CardRepository cards, CardFingerprint fingerprint)
public IssuedCard issue(UUID accountId)
public Card get(UUID cardId)
public List<Card> list(UUID accountId)
public Card block(UUID cardId)
public Card unblock(UUID cardId)
public Card cancel(UUID cardId)
```

- `issue`, en una transacción y en este orden: leer la cuenta con `findByIdForUpdate` (si no existe, `AccountNotFoundException`), comprobar que no tenga una tarjeta no cancelada (`Rule.ACTIVE_CARD_EXISTS`), generar el número con `SecureRandom`, repetir mientras su huella ya exista, y guardar.
- `createdAt` se trunca a microsegundos, como en `AccountService`: es la precisión de PostgreSQL.
- `block`, `unblock` y `cancel` leen la tarjeta con `findByIdForUpdate` dentro de una transacción. `get` y `list` son de solo lectura.
- Una tarjeta inexistente lanza `CardNotFoundException`; `list` de una cuenta inexistente, `AccountNotFoundException`.

- [ ] **Step 4: Comprobar que pasan**

Run: `./mvnw -B verify -Dtest=CardServiceTest -Dit.test=CardServiceIT`
Expected: BUILD SUCCESS, 1 test unitario y 6 de integración.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/com/example/bankaccount/application/IssuedCard.java src/main/java/com/example/bankaccount/application/CardService.java src/test/java/com/example/bankaccount/application/CardServiceTest.java src/test/java/com/example/bankaccount/application/CardServiceIT.java
git commit -m "feat: add card service"
```

---

### Task 7: Endpoints de tarjetas

**Files:**
- Create: `src/main/java/com/example/bankaccount/web/CardResponse.java`
- Create: `src/main/java/com/example/bankaccount/web/CardListResponse.java`
- Create: `src/main/java/com/example/bankaccount/web/IssuedCardResponse.java`
- Create: `src/main/java/com/example/bankaccount/web/CardController.java`
- Test: `src/test/java/com/example/bankaccount/web/CardControllerTest.java`
- Test: `src/test/java/com/example/bankaccount/BankAccountApiIT.java`

**Interfaces:**
- Consumes: `CardService`
- Consumes: `IssuedCard`
- Consumes: `Card`
- Consumes: `CardNumber`
- Consumes: `CardNotFoundException`
- Produces: `CardController`

`BankAccountApiIT` comprueba la lista exacta de rutas documentadas, así que hay que ampliarla en esta misma tarea.

- [ ] **Step 1: Escribir los tests**

`src/test/java/com/example/bankaccount/web/CardControllerTest.java`:

```java
package com.example.bankaccount.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.bankaccount.application.CardService;
import com.example.bankaccount.application.IssuedCard;
import com.example.bankaccount.domain.Account;
import com.example.bankaccount.domain.AccountNotFoundException;
import com.example.bankaccount.domain.BusinessRuleException;
import com.example.bankaccount.domain.BusinessRuleException.Rule;
import com.example.bankaccount.domain.Card;
import com.example.bankaccount.domain.CardNotFoundException;
import com.example.bankaccount.domain.CardNumber;
import com.example.bankaccount.domain.Currency;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(CardController.class)
class CardControllerTest {

    private static final UUID ACCOUNT = UUID.fromString("7b0c3c52-6a54-4a43-9f0e-0d6f0f3a1c11");
    private static final UUID CARD = UUID.fromString("0f6f7a52-5f0e-4d43-9d0c-2f3f7f6b8a10");
    private static final CardNumber NUMBER = new CardNumber("9999991234567893");

    // Comparado en modo estricto: un campo cardNumber de más haría fallar el test.
    private static final String CARD_JSON = """
            {
              "id": "0f6f7a52-5f0e-4d43-9d0c-2f3f7f6b8a10",
              "accountId": "7b0c3c52-6a54-4a43-9f0e-0d6f0f3a1c11",
              "holderName": "Ana Pérez",
              "maskedNumber": "**** **** **** 7893",
              "expiresOn": "2031-12-31",
              "status": "%s",
              "createdAt": "2026-12-27T15:04:05Z"
            }
            """;

    @Autowired
    MockMvc mvc;

    @MockitoBean
    CardService service;

    @Test
    void issuesCardsShowingTheFullNumberOnce() throws Exception {
        given(service.issue(ACCOUNT)).willReturn(new IssuedCard(card(), NUMBER));

        mvc.perform(post("/api/v1/accounts/{id}/cards", ACCOUNT))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/cards/" + CARD))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().json("""
                        {
                          "id": "0f6f7a52-5f0e-4d43-9d0c-2f3f7f6b8a10",
                          "accountId": "7b0c3c52-6a54-4a43-9f0e-0d6f0f3a1c11",
                          "holderName": "Ana Pérez",
                          "cardNumber": "9999991234567893",
                          "maskedNumber": "**** **** **** 7893",
                          "expiresOn": "2031-12-31",
                          "status": "ACTIVE",
                          "createdAt": "2026-12-27T15:04:05Z"
                        }
                        """, JsonCompareMode.STRICT));
    }

    @Test
    void keepsTheFullNumberOutOfLogs() {
        IssuedCard issued = new IssuedCard(card(), NUMBER);

        assertThat(issued.toString()).doesNotContain(NUMBER.value());
        assertThat(IssuedCardResponse.from(issued).toString()).doesNotContain(NUMBER.value());
    }

    @Test
    void returnsCardsWithoutTheFullNumber() throws Exception {
        given(service.get(CARD)).willReturn(card());
        given(service.list(ACCOUNT)).willReturn(List.of(card()));

        mvc.perform(get("/api/v1/cards/{id}", CARD))
                .andExpect(status().isOk())
                .andExpect(content().json(CARD_JSON.formatted("ACTIVE"), JsonCompareMode.STRICT));
        mvc.perform(get("/api/v1/accounts/{id}/cards", ACCOUNT))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"items\": [%s]}".formatted(CARD_JSON.formatted("ACTIVE")),
                        JsonCompareMode.STRICT));
    }

    @Test
    void changesTheStatus() throws Exception {
        Card blocked = card();
        blocked.block();
        Card cancelled = card();
        cancelled.cancel();
        given(service.block(CARD)).willReturn(blocked);
        given(service.unblock(CARD)).willReturn(card());
        given(service.cancel(CARD)).willReturn(cancelled);

        expectStatus("block", "BLOCKED");
        expectStatus("unblock", "ACTIVE");
        expectStatus("cancel", "CANCELLED");
    }

    @Test
    void reportsUnknownAccounts() throws Exception {
        given(service.issue(ACCOUNT)).willThrow(new AccountNotFoundException(ACCOUNT));
        given(service.list(ACCOUNT)).willThrow(new AccountNotFoundException(ACCOUNT));

        expectError("POST", "/api/v1/accounts/" + ACCOUNT + "/cards", 404, "ACCOUNT_NOT_FOUND");
        expectError("GET", "/api/v1/accounts/" + ACCOUNT + "/cards", 404, "ACCOUNT_NOT_FOUND");
    }

    @Test
    void reportsUnknownCards() throws Exception {
        CardNotFoundException notFound = new CardNotFoundException(CARD);
        given(service.get(CARD)).willThrow(notFound);
        given(service.block(CARD)).willThrow(notFound);
        given(service.unblock(CARD)).willThrow(notFound);
        given(service.cancel(CARD)).willThrow(notFound);

        expectError("GET", "/api/v1/cards/" + CARD, 404, "CARD_NOT_FOUND");
        for (String action : List.of("block", "unblock", "cancel")) {
            expectError("POST", "/api/v1/cards/" + CARD + "/" + action, 404, "CARD_NOT_FOUND");
        }
    }

    @Test
    void reportsBusinessRules() throws Exception {
        given(service.issue(ACCOUNT)).willThrow(new BusinessRuleException(Rule.ACTIVE_CARD_EXISTS));
        given(service.block(CARD)).willThrow(new BusinessRuleException(Rule.CARD_CANCELLED));
        given(service.unblock(CARD)).willThrow(new BusinessRuleException(Rule.CARD_CANCELLED));

        expectError("POST", "/api/v1/accounts/" + ACCOUNT + "/cards", 422, "ACTIVE_CARD_EXISTS");
        expectError("POST", "/api/v1/cards/" + CARD + "/block", 422, "CARD_CANCELLED");
        expectError("POST", "/api/v1/cards/" + CARD + "/unblock", 422, "CARD_CANCELLED");
    }

    @ParameterizedTest
    @CsvSource({
            "POST,/api/v1/accounts/abc/cards",
            "GET,/api/v1/accounts/abc/cards",
            "GET,/api/v1/cards/abc",
            "POST,/api/v1/cards/abc/block",
            "POST,/api/v1/cards/abc/unblock",
            "POST,/api/v1/cards/abc/cancel"})
    void rejectsMalformedIds(String method, String path) throws Exception {
        expectError(method, path, 400, "VALIDATION_ERROR");
        verifyNoInteractions(service);
    }

    private void expectStatus(String action, String expected) throws Exception {
        mvc.perform(post("/api/v1/cards/{id}/{action}", CARD, action))
                .andExpect(status().isOk())
                .andExpect(content().json(CARD_JSON.formatted(expected), JsonCompareMode.STRICT));
    }

    private void expectError(String method, String path, int status, String code) throws Exception {
        mvc.perform(request(HttpMethod.valueOf(method), path))
                .andExpect(status().is(status))
                .andExpect(jsonPath("$.code").value(code));
    }

    private static Card card() {
        Instant now = Instant.parse("2026-12-27T15:04:05Z");
        Account account = new Account(1, "Ana Pérez", Currency.PEN, now);
        ReflectionTestUtils.setField(account, "id", ACCOUNT);
        Card card = new Card(account, NUMBER, "fingerprint", now);
        ReflectionTestUtils.setField(card, "id", CARD);
        return card;
    }
}
```

En `src/test/java/com/example/bankaccount/BankAccountApiIT.java`, hacer estos reemplazos (cada texto aparece una sola vez):

1. Buscar:

```java
"/api/v1/accounts/{id}/movements", "/api/v1/transfers");
```

   Reemplazar por:

```java
"/api/v1/accounts/{id}/movements", "/api/v1/transfers",
                "/api/v1/accounts/{id}/cards", "/api/v1/cards/{cardId}", "/api/v1/cards/{cardId}/block",
                "/api/v1/cards/{cardId}/unblock", "/api/v1/cards/{cardId}/cancel");
```

2. Buscar:

```java
"/api/v1/accounts/{id}/withdrawals", "/api/v1/transfers")) {
```

   Reemplazar por:

```java
"/api/v1/accounts/{id}/withdrawals", "/api/v1/transfers", "/api/v1/accounts/{id}/cards")) {
```

- [ ] **Step 2: Comprobar que fallan**

Run: `./mvnw -B test-compile`
Expected: FAIL, no compila porque `CardController` no existe.

- [ ] **Step 3: Implementar**

DTO en `web`, records visibles solo en el paquete, con los campos en este orden:

- `CardResponse(UUID id, UUID accountId, String holderName, String maskedNumber, LocalDate expiresOn, String status, Instant createdAt)`, con `static CardResponse from(Card card)`.
- `CardListResponse(List<CardResponse> items)`, con `static CardListResponse from(List<Card> cards)`.
- `IssuedCardResponse`: los campos de `CardResponse` más `String cardNumber` antes de `maskedNumber`, con `static IssuedCardResponse from(IssuedCard issued)`. Su `toString()` no incluye el número completo, porque Spring escribe las respuestas en el log en nivel DEBUG.

`CardController`, bajo `/api/v1`:

| Ruta | Respuesta |
|---|---|
| `POST /accounts/{id}/cards` | `201`, `Location: /api/v1/cards/{cardId}`, `Cache-Control: no-store`, `IssuedCardResponse` |
| `GET /accounts/{id}/cards` | `CardListResponse` |
| `GET /cards/{cardId}` | `CardResponse` |
| `POST /cards/{cardId}/block`, `/unblock` y `/cancel` | `CardResponse` |

La emisión devuelve `ResponseEntity` y lleva además `@ResponseStatus(HttpStatus.CREATED)`, como `AccountController.open`: sin esa anotación, OpenAPI documenta `200`.

- [ ] **Step 4: Comprobar que pasan**

Run: `./mvnw -B verify -Dtest=CardControllerTest -Dit.test=BankAccountApiIT`
Expected: BUILD SUCCESS, 13 tests web y 3 de integración.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/com/example/bankaccount/web/CardResponse.java src/main/java/com/example/bankaccount/web/CardListResponse.java src/main/java/com/example/bankaccount/web/IssuedCardResponse.java src/main/java/com/example/bankaccount/web/CardController.java src/test/java/com/example/bankaccount/web/CardControllerTest.java src/test/java/com/example/bankaccount/BankAccountApiIT.java
git commit -m "feat: add card endpoints"
```

---

### Task 8: Flujo completo de tarjetas

**Files:**
- Test: `src/test/java/com/example/bankaccount/CardApiIT.java`

**Interfaces:**
- Consumes: `CardController`
- Produces: None

Comprueba piezas que ya existen, así que se espera que pase a la primera. Si falla, hay un defecto real: corregirlo en su clase, no relajar el test.

- [ ] **Step 1: Escribir el test**

`src/test/java/com/example/bankaccount/CardApiIT.java`:

```java
package com.example.bankaccount;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.bankaccount.support.IntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@IntegrationTest
class CardApiIT {

    @Autowired
    MockMvc mvc;

    @Test
    void completesTheCardLifecycle() throws Exception {
        String account = JsonPath.read(body(mvc.perform(post("/api/v1/accounts")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"holderName\": \"Ana Pérez\", \"currency\": \"PEN\"}"))), "$.id");

        String issued = body(issue(account).andExpect(status().isCreated()));
        String card = JsonPath.read(issued, "$.id");
        String number = JsonPath.read(issued, "$.cardNumber");
        assertThat(number).matches("999999[0-9]{10}");

        expectRule(issue(account), "ACTIVE_CARD_EXISTS");
        change(card, "block").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("BLOCKED"));
        change(card, "block").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("BLOCKED"));
        expectRule(issue(account), "ACTIVE_CARD_EXISTS");
        change(card, "unblock").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));
        change(card, "cancel").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        expectRule(change(card, "unblock"), "CARD_CANCELLED");

        String replacement = JsonPath.read(body(issue(account).andExpect(status().isCreated())), "$.id");
        String list = body(mvc.perform(get("/api/v1/accounts/{id}/cards", account))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].id").value(replacement))
                .andExpect(jsonPath("$.items[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$.items[1].id").value(card))
                .andExpect(jsonPath("$.items[1].status").value("CANCELLED")));
        String found = body(mvc.perform(get("/api/v1/cards/{id}", card)).andExpect(status().isOk()));
        assertThat(list + found).doesNotContain(number, "cardNumber");
    }

    private ResultActions issue(String account) throws Exception {
        return mvc.perform(post("/api/v1/accounts/{id}/cards", account));
    }

    private ResultActions change(String card, String action) throws Exception {
        return mvc.perform(post("/api/v1/cards/{id}/{action}", card, action));
    }

    private static void expectRule(ResultActions result, String code) throws Exception {
        result.andExpect(status().is(422)).andExpect(jsonPath("$.code").value(code));
    }

    private static String body(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }
}
```

- [ ] **Step 2: Ejecutar toda la verificación**

Run: `./mvnw -B verify`
Expected: BUILD SUCCESS, 157 tests unitarios y web, y 46 de integración.

- [ ] **Step 3: Commit**

```bash
git add src/test/java/com/example/bankaccount/CardApiIT.java
git commit -m "test: cover the card lifecycle through the API"
```

---

### Task 9: README

**Files:**
- Modify: `README.md`

**Interfaces:**
- Consumes: `CardController`
- Produces: None

- [ ] **Step 1: Actualizar el README**

- Introducción: mencionar que la API también emite tarjetas de débito.
- Antes de `## Tests`: fuera de la demo hay que definir `CARD_FINGERPRINT_KEY` con un valor secreto. Es la clave de la huella que detecta números repetidos; si se cambia, los anteriores dejan de detectarse.
- Reglas principales: una sola tarjeta vigente por cuenta, activa o bloqueada; cancelarla es definitivo y permite emitir otra. El número completo no se guarda: si se pierde la respuesta de emisión, hay que cancelar y emitir otra.
- Al final del bloque del recorrido con curl, que ya define `API`, `ANA`, `post` e `id_of`:

```bash
# Emitir una tarjeta: el número completo solo se muestra aquí
CARD=$(post "/accounts/$ANA/cards" '' | tee /dev/stderr | id_of); echo

# Bloquear, desbloquear y cancelar
post "/cards/$CARD/block" ''; echo
post "/cards/$CARD/unblock" ''; echo
post "/cards/$CARD/cancel" ''; echo

# Tarjetas de la cuenta, con el número enmascarado
curl -sS "$API/accounts/$ANA/cards"; echo
```

- [ ] **Step 2: Comprobar el recorrido**

El usuario puede tener la demo abierta (proyecto de Compose `bank-account-api`, puertos 55432 y 8080). Usar un proyecto y puertos propios, y no tocar los suyos. Si 55433 u 8081 están ocupados, parar y reportarlo.

```bash
lsof -nP -iTCP:55433 -iTCP:8081 -sTCP:LISTEN   # no debe mostrar nada
export COMPOSE_PROJECT_NAME=cards-readme-check DB_PORT=55433 SERVER_PORT=8081
docker compose up -d --wait
./mvnw spring-boot:run
```

En otra terminal, seguir el recorrido con curl completo con `API=http://localhost:8081/api/v1`.
Expected: Ana termina con `"balance":"70.00"`; `cardNumber` aparece solo al emitir; los estados pasan por `BLOCKED`, `ACTIVE` y `CANCELLED`; la lista final muestra una tarjeta `CANCELLED` enmascarada.

- [ ] **Step 3: Detener solo lo que se arrancó**

Detener esa aplicación por su PID y ejecutar `docker compose -p cards-readme-check down -v`. Nunca ejecutar `docker compose down` sin `-p cards-readme-check`: borraría la base de datos de la demo del usuario.

- [ ] **Step 4: Commit**

```bash
git add README.md
git commit -m "docs: document card issuance"
```
