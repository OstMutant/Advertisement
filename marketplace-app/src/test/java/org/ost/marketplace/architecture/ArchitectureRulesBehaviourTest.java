package org.ost.marketplace.architecture;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;
import org.ost.advertisement.fixture.OwnStarterCompliantFixture;
import org.ost.advertisement.fixture.OwnStarterHelperFixture;
import org.ost.advertisement.fixture.SiblingStarterViolatingFixture;
import org.ost.marketplace.fixture.RegisteredSnapshotFixture;
import org.ost.marketplace.fixture.SnapshotRegistrarFixture;
import org.ost.marketplace.fixture.SqlPredicateOutsideRepositoryFixture;
import org.ost.marketplace.fixture.UnregisteredSnapshotFixture;
import org.ost.orchestrator.fixture.TaxonAssignmentWriteCompliantFixture;
import org.ost.orchestrator.fixture.ThreeDomainPortsFixture;
import org.ost.orchestrator.fixture.TwoDomainPortsFixture;
import org.ost.provider.fixture.TaxonAssignmentWriteViolatingFixture;
import org.ost.taxon.repository.fixture.SqlPredicateInRepositoryFixture;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** Proves that every custom-condition rule of {@link ArchitectureRulesTest} fails on a violating fixture class and passes on a compliant one. */
class ArchitectureRulesBehaviourTest {

    private static boolean violates(ArchRule rule, Class<?>... fixtures) {
        JavaClasses imported = new ClassFileImporter().importClasses(fixtures);
        return rule.evaluate(imported).hasViolation();
    }

    /** Deliberate violation: a method taking Optional, used to prove the no_optional_method_parameters rule fires. */
    @SuppressWarnings("unused")
    static class OptionalParameterFixture {
        void take(Optional<String> value) {
        }
    }

    /** Compliant control: a plain String parameter, proving the same rule does not fire on normal signatures. */
    @SuppressWarnings("unused")
    static class NoOptionalParameterFixture {
        void take(String value) {
        }
    }

    @Test
    void noOptionalMethodParameters_failsOnAClassDeclaringOne() {
        assertThat(violates(ArchitectureRulesTest.no_optional_method_parameters, OptionalParameterFixture.class)).isTrue();
    }

    @Test
    void noOptionalMethodParameters_passesOnACompliantClass() {
        assertThat(violates(ArchitectureRulesTest.no_optional_method_parameters, NoOptionalParameterFixture.class)).isFalse();
    }

    @Test
    void startersMustNotImportSiblingStarters_failsOnAClassDependingOnASiblingStarter() {
        assertThat(violates(ArchitectureRulesTest.starters_must_not_import_sibling_starters,
                SiblingStarterViolatingFixture.class)).isTrue();
    }

    @Test
    void startersMustNotImportSiblingStarters_passesOnAClassDependingOnItsOwnStarterOnly() {
        assertThat(violates(ArchitectureRulesTest.starters_must_not_import_sibling_starters,
                OwnStarterCompliantFixture.class, OwnStarterHelperFixture.class)).isFalse();
    }

    @Test
    void startersMustRouteTaxonAssignmentWrites_failsOnAStarterClassCallingReplaceAssignments() {
        assertThat(violates(ArchitectureRulesTest.starters_must_route_taxon_assignment_writes_through_orchestrator,
                TaxonAssignmentWriteViolatingFixture.class)).isTrue();
    }

    @Test
    void startersMustRouteTaxonAssignmentWrites_passesOnAnOrchestratorClassCallingReplaceAssignments() {
        assertThat(violates(ArchitectureRulesTest.starters_must_route_taxon_assignment_writes_through_orchestrator,
                TaxonAssignmentWriteCompliantFixture.class)).isFalse();
    }

    @Test
    void orchestratorClassesDependOnAtMostTwoDomainPorts_failsOnAClassHoldingThree() {
        assertThat(violates(ArchitectureRulesTest.orchestrator_classes_depend_on_at_most_two_domain_ports,
                ThreeDomainPortsFixture.class)).isTrue();
    }

    @Test
    void orchestratorClassesDependOnAtMostTwoDomainPorts_passesOnAClassHoldingTwo() {
        assertThat(violates(ArchitectureRulesTest.orchestrator_classes_depend_on_at_most_two_domain_ports,
                TwoDomainPortsFixture.class)).isFalse();
    }

    @Test
    void sqlPredicatesAreBuiltOnlyInStarterRepositories_failsOnAClassOutsideARepositoryPackage() {
        assertThat(violates(ArchitectureRulesTest.sql_predicates_are_built_only_in_starter_repositories,
                SqlPredicateOutsideRepositoryFixture.class)).isTrue();
    }

    @Test
    void sqlPredicatesAreBuiltOnlyInStarterRepositories_passesOnAClassInAStarterRepositoryPackage() {
        assertThat(violates(ArchitectureRulesTest.sql_predicates_are_built_only_in_starter_repositories,
                SqlPredicateInRepositoryFixture.class)).isFalse();
    }

    @Test
    void auditSnapshotTypesAreRegisteredInJacksonConfig_failsOnASnapshotTheRegistrarDoesNotReference() {
        assertThat(violates(ArchitectureRulesTest.snapshotTypesAreRegisteredIn(SnapshotRegistrarFixture.class.getName()),
                UnregisteredSnapshotFixture.class, SnapshotRegistrarFixture.class)).isTrue();
    }

    @Test
    void auditSnapshotTypesAreRegisteredInJacksonConfig_passesOnASnapshotTheRegistrarReferences() {
        assertThat(violates(ArchitectureRulesTest.snapshotTypesAreRegisteredIn(SnapshotRegistrarFixture.class.getName()),
                RegisteredSnapshotFixture.class, SnapshotRegistrarFixture.class)).isFalse();
    }
}
