package com.example.bank;

import static com.tngtech.archunit.base.DescribedPredicate.describe;
import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.properties.HasName.Predicates.nameMatching;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.data.jpa.repository.Query;
import org.springframework.modulith.core.ApplicationModules;

/** Vigila los límites: entre contextos, según el mapa de contextos, y entre las capas de cada uno. */
class ArchitectureTest {

    private static final String BASE = "com.example.bank.";
    private static final List<String> CONTEXTS = List.of("customers", "accounts", "cards");

    private static final JavaClasses CLASSES = new ClassFileImporter()
            .withImportOption(new ImportOption.DoNotIncludeTests())
            .importPackages("com.example.bank");

    @Test
    void contextsRespectTheContextMap() {
        ApplicationModules.of(BankApplication.class).verify();
    }

    /** Solo Java, las clases base de shared, su propio dominio y los eventos que publica su contexto. */
    @ParameterizedTest
    @ValueSource(strings = {"customers", "accounts", "cards"})
    void theDomainIsPlainJava(String context) {
        classes().that().resideInAPackage(BASE + context + ".domain")
                .should().onlyDependOnClassesThat().resideInAnyPackage("java..", BASE + "shared", BASE + context,
                        BASE + context + ".domain")
                .check(CLASSES);
    }

    /** Lo que llega de otro contexto se traduce antes de entrar: nadie más lo ve. */
    @ParameterizedTest
    @ValueSource(strings = {"customers", "accounts", "cards"})
    void onlyTheAnticorruptionLayerKnowsOtherContexts(String context) {
        String[] others = CONTEXTS.stream().filter(other -> !other.equals(context))
                .map(other -> BASE + other + "..").toArray(String[]::new);

        noClasses().that().resideInAPackage(BASE + context + "..")
                .and(not(resideInAPackage("..infrastructure..")
                        .and(nameMatching(".*(Translator|EventsListener)(\\$.*)?"))))
                .should().dependOnClassesThat().resideInAnyPackage(others)
                .check(CLASSES);
    }

    /** Las consultas son textos: el compilador no ve si nombran la tabla o la entidad de otro contexto. */
    @Test
    void queriesOnlyNameTheirOwnTables() {
        List<JavaMethod> queries = CLASSES.stream().flatMap(type -> type.getMethods().stream())
                .filter(method -> method.isMetaAnnotatedWith(Query.class)).toList();

        assertThat(queries).isNotEmpty().allSatisfy(method -> {
            String context = contextOf(method.getOwner());
            String query = AnnotatedElementUtils.findMergedAnnotation(method.reflect(), Query.class).value();
            String sql = query.toLowerCase(Locale.ROOT).replace("\"", "");
            assertThat(CONTEXTS).filteredOn(schema -> sql.contains(schema + "."))
                    .as(method.getFullName()).isSubsetOf(context);
            assertThat(CLASSES.stream().filter(type -> type.isAnnotatedWith(Entity.class))
                    .filter(entity -> query.contains(entity.getSimpleName())))
                    .as(method.getFullName()).allMatch(entity -> contextOf(entity).equals(context));
        });
        noClasses().should().dependOnClassesThat().resideInAPackage("org.springframework.jdbc..")
                .orShould().callMethodWhere(describe("crea una consulta con EntityManager",
                        call -> call.getTargetOwner().isAssignableTo(EntityManager.class)
                                && call.getName().startsWith("create")))
                .because("solo se revisan las consultas de @Query")
                .check(CLASSES);
    }

    private static String contextOf(JavaClass type) {
        return type.getPackageName().substring(BASE.length()).split("\\.")[0];
    }

    @Test
    void useCasesDoNotKnowTheOuterLayers() {
        noClasses().that().resideInAPackage("..application..")
                .should().dependOnClassesThat().resideInAnyPackage("..infrastructure..", "..web..",
                        "jakarta.persistence..")
                .allowEmptyShould(true)
                .check(CLASSES);
    }
}
