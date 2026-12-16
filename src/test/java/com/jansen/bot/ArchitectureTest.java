package com.jansen.bot;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * Regras de arquitetura do AGENTS.md transformadas em testes (Fase 1 dos quality gates).
 * Se uma mudança violar uma regra, o build falha com a mensagem do {@code because(...)},
 * escrita para quem for corrigir (inclusive o agente de IA) entender o porquê.
 */
@AnalyzeClasses(packages = "com.jansen.bot", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule controllerNaoAcessaRepository =
            noClasses().that().resideInAPackage("..controller..")
                    .should().dependOnClassesThat().resideInAPackage("..repository..")
                    .because("AGENTS.md: lógica de negócio fica no Service; o Controller chama o Service, "
                            + "nunca o Repository direto");

    @ArchTest
    static final ArchRule dominioDoEnsaioNaoConheceInfraestrutura =
            noClasses().that().resideInAPackage("..rehearsal.domain..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage("..rehearsal.adapters..", "..rehearsal.application..",
                            "org.springframework..", "jakarta.persistence..")
                    .because("arquitetura hexagonal: o domínio não conhece framework, aplicação nem adapters; "
                            + "quem conhece o domínio são eles");

    @ArchTest
    static final ArchRule aplicacaoDoEnsaioNaoConheceAdapters =
            noClasses().that().resideInAPackage("..rehearsal.application..")
                    .should().dependOnClassesThat().resideInAPackage("..rehearsal.adapters..")
                    .because("arquitetura hexagonal: a aplicação fala com o mundo só pelas ports; "
                            + "os adapters implementam as ports");
}
