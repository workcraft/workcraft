package org.workcraft.plugins.circuit.utils;

import org.workcraft.formula.BooleanFormula;
import org.workcraft.formula.FormulaUtils;
import org.workcraft.formula.One;
import org.workcraft.formula.Zero;
import org.workcraft.formula.bdd.BddManager;
import org.workcraft.formula.bdd.JddBddManager;
import org.workcraft.formula.workers.BooleanWorker;
import org.workcraft.formula.workers.CleverBooleanWorker;
import org.workcraft.plugins.circuit.Circuit;
import org.workcraft.plugins.circuit.FunctionComponent;
import org.workcraft.plugins.circuit.FunctionContact;
import org.workcraft.plugins.stg.Stg;
import org.workcraft.plugins.stg.utils.StgUtils;
import org.workcraft.utils.FileUtils;
import org.workcraft.utils.SortUtils;
import org.workcraft.utils.WorkspaceUtils;
import org.workcraft.verification.VerificationDependency;
import org.workcraft.verification.VerificationGoal;
import org.workcraft.workspace.WorkspaceEntry;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Verification goals for a circuit (non-hierarchical) with respect to its environment STG. Different commands
 * (e.g. MPSat and Determinator) may perform the same goal.
 */
public final class CircuitVerificationGoals {

    // Reduces most functions to constants, so that BDDs are built only for the rest
    private static final BooleanWorker WORKER = CleverBooleanWorker.getInstance();

    private static final Predicate<WorkspaceEntry> CIRCUIT_APPLICABILITY
            = we -> WorkspaceUtils.isApplicable(we, Circuit.class);

    // The properties that are verified with respect to the environment are reported for non-hierarchical circuits
    private static final Predicate<WorkspaceEntry> FLAT_CIRCUIT_APPLICABILITY
            = we -> WorkspaceUtils.isApplicable(we, Circuit.class) && !isHierarchical(we);

    public static final VerificationGoal CONFORMATION = new VerificationGoal(
            "circuit.conformation", "Conformation to environment", FLAT_CIRCUIT_APPLICABILITY)
            .setOrder(10).setDependencies(CircuitVerificationGoals::getDependencies)
            .setVacuity(CircuitVerificationGoals::hasElementaryCycleOutputs,
                    "all outputs are free-running in environment STG");

    /**
     * Output persistency ignores scan-out and auxiliary output ports. They are recognised by names, and the
     * recognition depends on the global settings, hence the ignored signals are the exceptions of this goal.
     */
    public static final VerificationGoal OUTPUT_PERSISTENCY = new VerificationGoal(
            "circuit.output-persistency", "Output persistency", true,
            FLAT_CIRCUIT_APPLICABILITY, CircuitVerificationGoals::getOutputPersistencyExceptions)
            .setOrder(20).setDependencies(CircuitVerificationGoals::getDependencies)
            .setVacuity(CircuitVerificationGoals::hasOnlyEnvironmentOrStuckComponents,
                    "all gates are treated as environment or never switch");

    /**
     * An input that is an elementary cycle in the environment STG can always toggle, so the system never deadlocks.
     */
    public static final VerificationGoal DEADLOCK_FREENESS = new VerificationGoal(
            "circuit.deadlock-freeness", "Deadlock freeness", FLAT_CIRCUIT_APPLICABILITY)
            .setOrder(30).setDependencies(CircuitVerificationGoals::getDependencies)
            .setVacuity(CircuitVerificationGoals::hasElementaryCycleInput,
                    "free-running input in environment STG");

    public static final VerificationGoal DETERMINISED_DEADLOCK_FREENESS = new VerificationGoal(
            "circuit.determinised-deadlock-freeness", "Deadlock freeness after determinisation",
            FLAT_CIRCUIT_APPLICABILITY)
            .setOrder(40).setDependencies(CircuitVerificationGoals::getDependencies)
            .setVacuity(CircuitVerificationGoals::hasElementaryCycleInput,
                    "free-running input in environment STG");

    /**
     * The circuit is a refinement of its environment STG, which is used as the specification.
     */
    public static final VerificationGoal REFINEMENT = new VerificationGoal(
            "circuit.refinement", "Refinement of environment", CIRCUIT_APPLICABILITY)
            .setOrder(60).setReported(false).setDependencies(CircuitVerificationGoals::getDependencies);

    /**
     * The gates of the circuit implement the signals of its environment STG strictly.
     */
    public static final VerificationGoal STRICT_IMPLEMENTATION = new VerificationGoal(
            "circuit.strict-implementation", "Strict implementation", CIRCUIT_APPLICABILITY)
            .setOrder(70).setReported(false).setDependencies(CircuitVerificationGoals::getDependencies);

    /**
     * N-way conformation of the reference STGs of the circuit components (and of its environment), which makes
     * sense only for a hierarchical circuit, i.e. one with components that have refinement models. It applies to
     * every hierarchical circuit of a design, not only to its root: each is composed with the refinement models of
     * its own components, one level down (see getHierarchyDependencies).
     */
    public static final VerificationGoal NWAY_CONFORMATION = new VerificationGoal(
            "circuit.nway-conformation", "N-way conformation", true,
            CircuitVerificationGoals::isHierarchical, null)
            .setOrder(50).setDependencies(CircuitVerificationGoals::getHierarchyDependencies);

    static {
        DEADLOCK_FREENESS.setFallback(DETERMINISED_DEADLOCK_FREENESS);
    }

    private CircuitVerificationGoals() {
    }

    private static boolean isHierarchical(WorkspaceEntry we) {
        Circuit circuit = WorkspaceUtils.getAs(we, Circuit.class);
        return (circuit != null) && circuit.getFunctionComponents().stream()
                .anyMatch(component -> component.getRefinementFile() != null);
    }

    /**
     * An output is stuck (never switches) if its functions, with the inputs driven by stuck outputs replaced by
     * their initial values, keep it at its initial value, e.g. a buffer or an AND gate driven by constant 0.
     * All outputs are assumed stuck at first, and those that can switch are dropped until none is left to drop.
     * Starting from all outputs finds loops that hold their values, e.g. a C-element with stuck inputs.
     */
    private static boolean hasOnlyEnvironmentOrStuckComponents(WorkspaceEntry we) {
        Circuit circuit = WorkspaceUtils.getAs(we, Circuit.class);
        Collection<FunctionComponent> components = circuit.getFunctionComponents();
        if (components.isEmpty()) {
            return false;
        }
        if (components.stream().allMatch(FunctionComponent::getIsEnvironment)) {
            return true;
        }
        Set<FunctionContact> stuckOutputs = new HashSet<>();
        for (FunctionComponent component : components) {
            stuckOutputs.addAll(component.getFunctionOutputs());
        }
        try (BddManager bddManager = new JddBddManager()) {
            boolean changed = true;
            while (changed) {
                changed = false;
                for (FunctionComponent component : components) {
                    Set<FunctionContact> switchingOutputs = getSwitchingOutputs(circuit, component, stuckOutputs,
                            bddManager);

                    if (!switchingOutputs.isEmpty() && !component.getIsEnvironment()) {
                        return false;
                    }
                    changed |= stuckOutputs.removeAll(switchingOutputs);
                }
            }
        }
        return true;
    }

    private static Set<FunctionContact> getSwitchingOutputs(Circuit circuit, FunctionComponent component,
            Set<FunctionContact> stuckOutputs, BddManager bddManager) {

        Map<FunctionContact, BooleanFormula> inputValues = getStuckInputValues(circuit, component, stuckOutputs);
        return component.getFunctionOutputs().stream()
                .filter(output -> stuckOutputs.contains(output) && !isStuck(output, inputValues, bddManager))
                .collect(Collectors.toSet());
    }

    private static Map<FunctionContact, BooleanFormula> getStuckInputValues(Circuit circuit,
            FunctionComponent component, Set<FunctionContact> stuckOutputs) {

        Map<FunctionContact, BooleanFormula> result = new HashMap<>();
        for (FunctionContact input : component.getFunctionInputs()) {
            if ((CircuitUtils.findDriver(circuit, input, false) instanceof FunctionContact driver)
                    && stuckOutputs.contains(driver)) {

                result.put(input, driver.getInitToOne() ? One.getInstance() : Zero.getInstance());
            }
        }
        return result;
    }

    /**
     * The rules follow CircuitUtils.cannotRise and cannotFall, but constants are detected with BDDs, e.g.
     * a function that reduces to (s + !s) is recognised as constant 1.
     */
    private static boolean isStuck(FunctionContact output, Map<FunctionContact, BooleanFormula> inputValues,
            BddManager bddManager) {

        BooleanFormula setFunction = FormulaUtils.replace(output.getSetFunction(), inputValues, WORKER);
        BooleanFormula resetFunction = FormulaUtils.replace(output.getResetFunction(), inputValues, WORKER);
        if (output.getInitToOne()) {
            return (resetFunction != null) ? bddManager.isEquivalentToConstant0(resetFunction)
                    : bddManager.isEquivalentToConstant1(setFunction);
        }
        return (setFunction != null) ? bddManager.isEquivalentToConstant0(setFunction)
                : bddManager.isEquivalentToConstant1(resetFunction);
    }

    /**
     * Signal types of the environment STG are ignored, as verification takes them from the circuit interface.
     */
    private static boolean hasElementaryCycleOutputs(WorkspaceEntry we) {
        Circuit circuit = WorkspaceUtils.getAs(we, Circuit.class);
        Stg envStg = loadEnvironmentStg(circuit);
        return (envStg != null) && CircuitUtils.getOutputPortNames(circuit).stream()
                .allMatch(signal -> StgUtils.isElementaryCycle(envStg, signal));
    }

    private static boolean hasElementaryCycleInput(WorkspaceEntry we) {
        Circuit circuit = WorkspaceUtils.getAs(we, Circuit.class);
        Stg envStg = loadEnvironmentStg(circuit);
        return (envStg != null) && CircuitUtils.getInputPortNames(circuit).stream()
                .anyMatch(signal -> StgUtils.isElementaryCycle(envStg, signal));
    }

    private static Stg loadEnvironmentStg(Circuit circuit) {
        // A missing environment is a valid state, so it must not be reported as a loading error
        File envFile = circuit.getEnvironmentFile();
        return FileUtils.isReadableFile(envFile) ? StgUtils.loadOrImportStg(envFile) : null;
    }

    private static String getOutputPersistencyExceptions(WorkspaceEntry we) {
        Circuit circuit = WorkspaceUtils.getAs(we, Circuit.class);
        if (circuit == null) {
            return "";
        }
        return String.join(", ", SortUtils.getSortedNatural(ScanUtils.getScanoutAndAuxiliarySignals(circuit)));
    }

    /**
     * Results of verifying a circuit depend on its environment STG, which is an external file. The environment may
     * be absent, which is a valid state that has its own hash.
     */
    public static List<VerificationDependency> getDependencies(WorkspaceEntry we) {
        Circuit circuit = WorkspaceUtils.getAs(we, Circuit.class);
        return List.of(new VerificationDependency(circuit.getEnvironmentFile()));
    }

    /**
     * Results of verifying a hierarchical circuit depend on the environment STG and on the refinement model of
     * each component. The composition is two-level, i.e. it does not look into the models referenced by refinements.
     * A refinement model that is used by several components is a single dependency, which lists these components.
     */
    public static List<VerificationDependency> getHierarchyDependencies(WorkspaceEntry we) {
        List<VerificationDependency> result = new ArrayList<>(getDependencies(we));
        Circuit circuit = WorkspaceUtils.getAs(we, Circuit.class);
        Map<File, List<String>> fileToComponents = new LinkedHashMap<>();
        for (FunctionComponent component : circuit.getFunctionComponents()) {
            File file = component.getRefinementFile();
            if (file != null) {
                fileToComponents.computeIfAbsent(file.getAbsoluteFile(), key -> new ArrayList<>())
                        .add(circuit.getComponentReference(component));
            }
        }
        for (Map.Entry<File, List<String>> entry : fileToComponents.entrySet()) {
            List<String> components = SortUtils.getSortedNatural(entry.getValue());
            result.add(new VerificationDependency(entry.getKey(), components));
        }
        return result;
    }

    /**
     * Goals that are verified by the combined command, in the order of verification.
     */
    public static List<VerificationGoal> getGoals(boolean conformation, boolean persistency, boolean deadlock,
            boolean determinisedDeadlock) {

        List<VerificationGoal> result = new ArrayList<>();
        if (conformation) {
            result.add(CONFORMATION);
        }
        if (persistency) {
            result.add(OUTPUT_PERSISTENCY);
        }
        if (deadlock) {
            result.add(DEADLOCK_FREENESS);
        }
        if (determinisedDeadlock) {
            result.add(DETERMINISED_DEADLOCK_FREENESS);
        }
        return result;
    }

}
