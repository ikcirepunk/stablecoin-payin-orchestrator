package co.tumipay.payin;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

/** Gradle ya impide que el dominio use Spring. Aquí se verifica lo que el classpath no puede expresar. */
class ArchitectureTest {

    private static final String ROOT = "co.tumipay.payin";
    private static final JavaClasses CODE = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages(ROOT);

    @Test
    void theDomainIsPlainJava() {
        classes().that().resideInAPackage(ROOT + ".domain..")
                .should().onlyDependOnClassesThat().resideInAnyPackage("java..", ROOT + ".domain..")
                .check(CODE);
    }

    @Test
    void eachKindOfDomainTypeHasItsPackage() {
        classes().that().resideInAPackage(ROOT + ".domain..").and().areTopLevelClasses().and().areEnums()
                .should().resideInAPackage("..enums").check(CODE);
        classes().that().resideInAPackage(ROOT + ".domain..").and().areTopLevelClasses().and().areInterfaces()
                .should().resideInAPackage("..port").check(CODE);
        classes().that().resideInAPackage(ROOT + ".domain..").and().areAssignableTo(RuntimeException.class)
                .should().resideInAPackage("..exception").check(CODE);
    }

    @Test
    void eachUseCaseKeepsItsPortsAndExceptionsApart() {
        String[] useCases = {ROOT + ".application.command..", ROOT + ".application.query.."};
        classes().that().resideInAnyPackage(useCases).and().areTopLevelClasses().and().areInterfaces()
                .should().resideInAPackage("..port").check(CODE);
        classes().that().resideInAnyPackage(useCases).and().areAssignableTo(RuntimeException.class)
                .should().resideInAPackage("..exception").check(CODE);
        classes().that().resideInAnyPackage(useCases).and().haveSimpleNameEndingWith("Handler")
                .should().resideInAnyPackage("..command.*", "..query.*").check(CODE);
    }

    @Test
    void theApplicationDependsOnlyOnTheDomain() {
        classes().that().resideInAPackage(ROOT + ".application..")
                .should().onlyDependOnClassesThat()
                .resideInAnyPackage("java..", ROOT + ".domain..", ROOT + ".application..")
                .check(CODE);
    }

    @Test
    void commandsAndQueriesDoNotKnowEachOther() {
        noClasses().that().resideInAPackage("..application.command..")
                .should().dependOnClassesThat().resideInAPackage("..application.query..").check(CODE);
        noClasses().that().resideInAPackage("..application.query..")
                .should().dependOnClassesThat().resideInAPackage("..application.command..").check(CODE);
    }

    @Test
    void queriesDoNotUseTheAggregate() {
        noClasses().that().resideInAPackage("..application.query..")
                .should().dependOnClassesThat().haveSimpleName("PayinOrder")
                .orShould().dependOnClassesThat().haveSimpleName("PayinOrderRepository").check(CODE);
    }

    @Test
    void inboundAndOutboundAdaptersAreIndependent() {
        noClasses().that().resideInAPackage("..adapter.in..")
                .should().dependOnClassesThat().resideInAPackage("..adapter.out..").check(CODE);
        noClasses().that().resideInAPackage("..adapter.out..")
                .should().dependOnClassesThat().resideInAPackage("..adapter.in..").check(CODE);
    }

    @Test
    void noFloatingPointAnywhere() {
        for (Class<?> type : new Class<?>[] {double.class, float.class, Double.class, Float.class}) {
            noFields().should().haveRawType(type).check(CODE);
            noMethods().should().haveRawReturnType(type).check(CODE);
        }
    }
}
