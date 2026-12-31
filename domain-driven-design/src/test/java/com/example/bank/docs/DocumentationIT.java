package com.example.bank.docs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.example.bank.accounts.application.AccountHolders;
import com.example.bank.accounts.application.AccountService;
import com.example.bank.accounts.domain.AccountRule;
import com.example.bank.cards.application.CardService;
import com.example.bank.cards.domain.CardRule;
import com.example.bank.customers.domain.CustomerRule;
import com.example.bank.shared.BusinessRule;
import com.example.bank.shared.web.ApiErrors;
import com.example.bank.support.IntegrationTest;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
class DocumentationIT {

    @Autowired
    MockMvc mvc;

    @Test
    void theErrorTableMatchesTheApi() throws Exception {
        List<String> documented = Docs.table("06-arquitectura.md", "Código", "HTTP", "Cuándo").stream()
                .map(row -> Docs.code(row.get(0)).getFirst()).toList();

        assertThat(documented).doesNotHaveDuplicates().containsExactlyInAnyOrderElementsOf(codesOfTheApi());
    }

    /** Las anotaciones de los controladores llevan los códigos como texto: aquí se comparan con las reglas. */
    @Test
    void theApiPublishesEveryRule() throws Exception {
        Stream<String> rules = Stream.<BusinessRule[]>of(CustomerRule.values(), AccountRule.values(),
                CardRule.values()).flatMap(Stream::of).map(BusinessRule::name);
        Stream<String> others = Stream.of(AccountHolders.CUSTOMER_NOT_FOUND, AccountService.ACCOUNT_NOT_FOUND,
                CardService.CARD_NOT_FOUND, ApiErrors.VALIDATION_ERROR, ApiErrors.TEMPORARILY_UNAVAILABLE);

        assertThat(codesOfTheApi()).isEqualTo(new TreeSet<>(Stream.concat(rules, others).toList()));
    }

    private Set<String> codesOfTheApi() throws Exception {
        String docs = mvc.perform(get("/v3/api-docs")).andReturn().getResponse().getContentAsString();
        return new TreeSet<>(JsonPath.<List<String>>read(docs, "$.paths..code.enum[*]"));
    }
}
