package com.cairedine.finance.app.macro.margindebt;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * Règles de dépendance hexagonales du sous-package {@code macro.margindebt}.
 */
@AnalyzeClasses(packages = "com.cairedine.finance.app.macro.margindebt", importOptions = ImportOption.DoNotIncludeTests.class)
class MarginDebtArchitectureTest {

    private static final String ROOT = "com.cairedine.finance.app.macro.margindebt.";
    private static final String DOMAIN = ROOT + "domain..";
    private static final String PORT_IN = ROOT + "domain.port.in..";
    private static final String PORT_OUT = ROOT + "domain.port.out..";
    private static final String APPLICATION = ROOT + "application..";
    private static final String INFRASTRUCTURE = ROOT + "infrastructure..";
    private static final String WEB = ROOT + "infrastructure.web..";
    private static final String[] ADAPTERS = {
            ROOT + "infrastructure.finra..", ROOT + "infrastructure.fred..",
            ROOT + "infrastructure.shiller..", ROOT + "infrastructure.store.."
    };

    @ArchTest
    static final ArchRule domain_depends_only_on_java_and_shared_exceptions = classes().that().resideInAPackage(DOMAIN)
            .should().onlyDependOnClassesThat().resideInAnyPackage("java..", DOMAIN, "com.cairedine.finance.app.shared.exceptions..");

    @ArchTest
    static final ArchRule application_does_not_depend_on_infrastructure = noClasses().that().resideInAPackage(APPLICATION)
            .should().dependOnClassesThat().resideInAPackage(INFRASTRUCTURE);

    @ArchTest
    static final ArchRule web_only_uses_input_ports = noClasses().that().resideInAPackage(WEB)
            .should().dependOnClassesThat(resideInAPackage(PORT_OUT)
                    .or(resideInAPackage(APPLICATION))
                    .or(resideInAPackage(ROOT + "domain.service.."))
                    .or(resideInAPackage(INFRASTRUCTURE).and(resideInAPackage(WEB).negate())));

    @ArchTest
    static final ArchRule adapters_do_not_use_input_side = noClasses().that().resideInAnyPackage(ADAPTERS)
            .should().dependOnClassesThat().resideInAnyPackage(PORT_IN, APPLICATION, WEB);

    @ArchTest
    static final ArchRule input_ports_are_implemented_by_application = classes()
            .that().implement(resideInAPackage(PORT_IN)).should().resideInAPackage(APPLICATION);

    @ArchTest
    static final ArchRule output_ports_are_implemented_by_adapters = classes()
            .that().implement(resideInAPackage(PORT_OUT)).should().resideInAnyPackage(ADAPTERS);
}
