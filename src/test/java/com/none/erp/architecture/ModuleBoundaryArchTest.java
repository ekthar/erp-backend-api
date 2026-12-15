package com.none.erp.architecture;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.tngtech.archunit.library.dependencies.SliceRule;

import static com.tngtech.archunit.library.Architectures.layeredArchitecture;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

/**
 * ArchUnit boundary and layering guards over the whole application. Plain unit test:
 * no Spring context, no Docker. Classes are imported from {@code com.none.erp} with tests excluded.
 *
 * <p>Where the current tree carries documented pre-existing cross-module coupling, the affected
 * edges are tolerated via explicit, commented allowlists that name the owning epic. New violations
 * outside those allowlists fail the build.
 */
class ModuleBoundaryArchTest {

    private static final String BASE_PACKAGE = "com.none.erp";
    private static final String SHARED_MODULE = "shared";

    private static final Pattern MODULE_OF =
            Pattern.compile("^com\\.none\\.erp\\.([a-z]+)\\.");

    /**
     * Documented, tolerated cross-module edges onto another module's ..domain.repository.. or
     * ..infrastructure.persistence.. packages. Each entry is a consumer -> owner pair carried over
     * from before EPIC-C, with the owning/relevant epic noted. The rule still fails on any NEW edge.
     */
    private static final Set<String> ALLOWED_INTERNAL_EDGES = Set.of(
            // reads/coupling relocated or owned by other epics
            "adjustment->inventory",   // inventory movement posting (pre-existing operational coupling)
            "auth->user",              // users co-owned by auth+user (by-design)
            "coupon->pricing",         // coupon backed by promotion (pre-existing)
            "coupon->sale",            // redemption attribution (pre-existing)
            "payment->sale",           // payment attribution to sale (future payment epic)
            "pricing->coupon",         // promotion/coupon linkage (pre-existing)
            "product->barcode",        // catalog satellite wiring (pre-existing)
            "product->brand",          // catalog satellite wiring (pre-existing)
            "product->category",       // catalog satellite wiring (pre-existing)
            "register->store",         // register bound to store (pre-existing)
            "sale->inventory",         // stock decrement during checkout (pre-existing operational)
            "sale->payment",           // payment capture during checkout (future payment epic)
            "sale->register",          // register session validation during checkout (pre-existing)
            "sale->tax",               // PR #2 server-authoritative GST: DefaultSaleTaxContextResolver reads
                                       // tax EffectiveTaxRateRepository + TaxRegistrationRepository for line rates/reg state
            "sale->customer",          // PR #2 server-authoritative GST: CustomerAddressShipToStateResolver reads
                                       // customer CustomerRepository to resolve ship-to state for inter-state supply
            "transfer->inventory",     // stock movement posting on transfer (pre-existing operational)
            "purchasing->accounting",  // PR issue #73: AccountingPostingContract moved to accounting.contract;
                                       // purchasing consumes the posting port while accounting consumes
                                       // purchasing's PurchaseReceivedEvent (documented on the contract)
            "shared->auth");           // security infra reads permissions for the auth cache (by-design cross-cutting)

    private static JavaClasses classes;

    @BeforeAll
    static void importClasses() {
        // Import directly from the compiled main-classes directory. The surefire forked JVM does
        // not expose target/classes through the classloader resource scan that importPackages()
        // relies on, so we resolve the location explicitly. target/classes holds only the main
        // (non-test) classes, so DO_NOT_INCLUDE_TESTS is honoured by construction.
        classes = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPath(java.nio.file.Paths.get("target/classes"));
    }

    @Test
    void modulesDoNotReachIntoAnotherModulesInternals() {
        ArchRule rule = com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes()
                .that().resideInAPackage(BASE_PACKAGE + "..")
                .should(notDependOnForeignInternals())
                .because("cross-module dependencies must go through ..application.service/..contract or shared, "
                        + "never another module's ..domain.repository.. or ..infrastructure.persistence..");
        rule.check(classes);
    }

    @Test
    void moduleSlicesAreFreeOfCycles() {
        SliceRule rule = slices()
                .matching(BASE_PACKAGE + ".(*)..")
                .namingSlices("$1")
                .should().beFreeOfCycles()
                // shared is a cross-cutting slice every module legitimately depends on
                .ignoreDependency(residesInShared(), com.tngtech.archunit.base.DescribedPredicate.alwaysTrue())
                .ignoreDependency(com.tngtech.archunit.base.DescribedPredicate.alwaysTrue(), residesInShared());

        // Ignore ONLY the specific documented consumer->owner package edges (the same pairs the
        // boundary rule tolerates), not every dependency leaving a module that happens to be a
        // consumer of some allowlisted edge. This keeps the cycle guard's teeth: a genuinely new
        // cycle introduced from sale/product/coupon (which own allowlisted edges) is still caught,
        // because only the exact consumer->owner edge is suppressed, not the origin module wholesale.
        for (String edge : ALLOWED_INTERNAL_EDGES) {
            String[] pair = edge.split("->");
            rule = rule.ignoreDependency(residesInModule(pair[0]), residesInModule(pair[1]));
        }

        rule.check(classes);
    }

    @Test
    void presentationDoesNotDependOnInfrastructurePersistence() {
        // Focused, defensible layering assertion. Full strict layering surfaces broad pre-existing
        // debt (services touching sibling infrastructure) that is out of EPIC-C scope; the highest
        // integrity risk a boundary epic must lock is presentation reaching directly into
        // infrastructure persistence, bypassing the application/domain layers. Documented in FEAT-C.
        ArchRule rule = com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses()
                .that().resideInAPackage("..presentation..")
                .should().dependOnClassesThat().resideInAPackage("..infrastructure.persistence..")
                .because("controllers must go through application services, never straight into jOOQ repositories");
        rule.check(classes);
    }

    @Test
    void presentationIsALeafLayerAccessedByNobody() {
        // Defensible layering invariant that holds on the current tree: the presentation layer is a
        // leaf - no application/domain/infrastructure class may depend back on a controller/advice.
        // Strict presentation->application->domain and "infrastructure implements domain ports"
        // layering is NOT asserted whole-app here: infrastructure legitimately depends on domain
        // (repository ports + entities), which the strict rule flags as 182 pre-existing accesses.
        // That broad enforcement is out of EPIC-C scope; documented in FEAT-C findings.
        ArchRule rule = layeredArchitecture().consideringOnlyDependenciesInLayers()
                .layer("Presentation").definedBy("..presentation..")
                .layer("Application").definedBy("..application..")
                .layer("Domain").definedBy("..domain..")
                .layer("Infrastructure").definedBy("..infrastructure..")
                .whereLayer("Presentation").mayNotBeAccessedByAnyLayer()
                .ignoreDependency(residesInShared(), com.tngtech.archunit.base.DescribedPredicate.alwaysTrue())
                .ignoreDependency(com.tngtech.archunit.base.DescribedPredicate.alwaysTrue(), residesInShared());
        rule.check(classes);
    }

    private static ArchCondition<JavaClass> notDependOnForeignInternals() {
        return new ArchCondition<>("not depend on another module's domain.repository or infrastructure.persistence") {
            @Override
            public void check(JavaClass item, ConditionEvents events) {
                String consumerModule = moduleOf(item.getName());
                if (consumerModule == null) {
                    return;
                }
                for (var access : item.getDirectDependenciesFromSelf()) {
                    String targetName = access.getTargetClass().getName();
                    String targetModule = moduleOf(targetName);
                    if (targetModule == null || targetModule.equals(consumerModule)
                            || targetModule.equals(SHARED_MODULE)) {
                        continue;
                    }
                    boolean foreignInternal = targetName.contains(".domain.repository.")
                            || targetName.contains(".infrastructure.persistence.");
                    if (!foreignInternal) {
                        continue;
                    }
                    String edge = consumerModule + "->" + targetModule;
                    if (ALLOWED_INTERNAL_EDGES.contains(edge)) {
                        continue;
                    }
                    events.add(SimpleConditionEvent.violated(item,
                            "New cross-module internal dependency " + edge + ": "
                                    + item.getName() + " -> " + targetName
                                    + " (route via a *Contract or add to ALLOWED_INTERNAL_EDGES with justification)"));
                }
            }
        };
    }

    private static com.tngtech.archunit.base.DescribedPredicate<JavaClass> residesInShared() {
        return new com.tngtech.archunit.base.DescribedPredicate<>("resides in shared module") {
            @Override
            public boolean test(JavaClass javaClass) {
                return SHARED_MODULE.equals(moduleOf(javaClass.getName()));
            }
        };
    }

    private static com.tngtech.archunit.base.DescribedPredicate<JavaClass> residesInModule(String module) {
        return new com.tngtech.archunit.base.DescribedPredicate<>("resides in module " + module) {
            @Override
            public boolean test(JavaClass javaClass) {
                return module.equals(moduleOf(javaClass.getName()));
            }
        };
    }

    private static String moduleOf(String className) {
        Matcher matcher = MODULE_OF.matcher(className);
        return matcher.find() ? matcher.group(1) : null;
    }

    // Retained to document the layer name map; not executed but keeps the layer vocabulary explicit.
    @SuppressWarnings("unused")
    private static final Map<String, String> LAYER_PACKAGES = Map.of(
            "Presentation", "..presentation..",
            "Application", "..application..",
            "Domain", "..domain..",
            "Infrastructure", "..infrastructure..");
}
