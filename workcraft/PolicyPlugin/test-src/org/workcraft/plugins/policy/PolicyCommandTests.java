package org.workcraft.plugins.policy;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.workcraft.Framework;
import org.workcraft.plugins.mpsat_verification.MpsatVerificationSettings;
import org.workcraft.plugins.petri.Petri;
import org.workcraft.plugins.petri.PetriDescriptor;
import org.workcraft.plugins.petri.Place;
import org.workcraft.plugins.petri.Transition;
import org.workcraft.plugins.petri.VisualPetri;
import org.workcraft.plugins.petri.VisualPlace;
import org.workcraft.plugins.petri.utils.ConnectionUtils;
import org.workcraft.plugins.petri.VisualTransition;
import org.workcraft.plugins.policy.commands.BundleTransitionTransformationCommand;
import org.workcraft.plugins.policy.commands.DeadlockFreenessVerificationCommand;
import org.workcraft.plugins.policy.commands.PetriToPolicyConversionCommand;
import org.workcraft.plugins.policy.commands.PolicyToPetriConversionCommand;
import org.workcraft.utils.BackendUtils;
import org.workcraft.utils.DesktopApi;
import org.workcraft.utils.WorkspaceUtils;
import org.workcraft.workspace.ModelEntry;
import org.workcraft.workspace.WorkspaceEntry;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

class PolicyCommandTests {

    @BeforeAll
    static void init() {
        Framework framework = Framework.getInstance();
        framework.init();
        framework.resetConfig();
    }

    private static WorkspaceEntry createPetriWork(String name) {
        VisualPetri petri = new VisualPetri(new Petri());
        VisualPlace p0 = petri.createPlace("p0", null);
        p0.getReferencedComponent().setTokens(1);
        VisualPlace p1 = petri.createPlace("p1", null);
        VisualTransition t0 = petri.createTransition("t0", null);
        PolicyTestUtils.connect(petri, p0, t0);
        PolicyTestUtils.connect(petri, t0, p1);
        return Framework.getInstance().createWork(new ModelEntry(new PetriDescriptor(), petri), name);
    }

    @Test
    void testPetriToPolicyConversion() {
        Framework framework = Framework.getInstance();
        WorkspaceEntry petriWe = createPetriWork("petri");
        PetriToPolicyConversionCommand command = new PetriToPolicyConversionCommand();
        Assertions.assertEquals("Policy Net", command.getDisplayName());
        Assertions.assertTrue(command.isApplicableTo(petriWe));

        WorkspaceEntry policyWe = command.execute(petriWe);
        Policy policy = WorkspaceUtils.getAs(policyWe, Policy.class);
        Assertions.assertEquals(2, policy.getPlaces().size());
        Assertions.assertEquals(1, policy.getTransitions().size());
        Assertions.assertInstanceOf(BundledTransition.class, policy.getTransitions().iterator().next());
        Assertions.assertTrue(policy.getBundles().isEmpty());
        Assertions.assertEquals(1, policy.getPlaces().stream().mapToInt(Place::getTokens).sum());
        Assertions.assertFalse(command.isApplicableTo(policyWe));

        framework.closeWork(petriWe);
        framework.closeWork(policyWe);
    }

    @Test
    void testHierarchicalPetriToPolicyConversion() {
        Framework framework = Framework.getInstance();
        WorkspaceEntry petriWe = createPetriWork("hierarchical");
        VisualPetri petri = WorkspaceUtils.getAs(petriWe, VisualPetri.class);
        petri.createVisualPage(petri.getRoot());

        Assertions.assertNull(new PetriToPolicyConversionCommand().execute(petriWe));

        framework.closeWork(petriWe);
    }

    @Test
    void testPolicyToPetriConversionWithoutBundles() {
        Framework framework = Framework.getInstance();
        WorkspaceEntry policyWe = PolicyTestUtils.createWork(PolicyTestUtils.createParallelFlows(), "flows");
        PolicyToPetriConversionCommand command = new PolicyToPetriConversionCommand();
        Assertions.assertEquals("Petri Net", command.getDisplayName());
        Assertions.assertTrue(command.isApplicableTo(policyWe));

        WorkspaceEntry petriWe = command.execute(policyWe);
        Petri petri = WorkspaceUtils.getAs(petriWe, Petri.class);
        Assertions.assertEquals(4, petri.getPlaces().size());
        Assertions.assertEquals(2, petri.getTransitions().size());
        Assertions.assertEquals(2, petri.getPlaces().stream().mapToInt(Place::getTokens).sum());
        Assertions.assertEquals(Set.of("t0", "t1"), petri.getTransitions().stream()
                .map(petri::getNodeReference).collect(Collectors.toSet()));

        Assertions.assertFalse(command.isApplicableTo(petriWe));

        framework.closeWork(policyWe);
        framework.closeWork(petriWe);
    }

    @Test
    void testPolicyToPetriConversionWithBundle() {
        Framework framework = Framework.getInstance();
        VisualPolicy policy = PolicyTestUtils.createParallelFlows();
        policy.bundleTransitions(policy.getVisualBundledTransitions());
        Assertions.assertEquals(1, policy.getVisualBundles().size());
        WorkspaceEntry policyWe = PolicyTestUtils.createWork(policy, "bundled");

        WorkspaceEntry petriWe = new PolicyToPetriConversionCommand().execute(policyWe);
        Petri petri = WorkspaceUtils.getAs(petriWe, Petri.class);

        // The bundle becomes a single transition that consumes from and produces to all places
        Assertions.assertEquals(4, petri.getPlaces().size());
        Assertions.assertEquals(1, petri.getTransitions().size());
        Transition bundle = petri.getTransitions().iterator().next();
        Assertions.assertEquals(2, petri.getPreset(bundle).size());
        Assertions.assertEquals(2, petri.getPostset(bundle).size());

        framework.closeWork(policyWe);
        framework.closeWork(petriWe);
    }

    @Test
    void testPolicyToPetriConversionWithLocalityAndReadArc() throws Exception {
        Framework framework = Framework.getInstance();
        VisualPolicy policy = PolicyTestUtils.createParallelFlows();
        VisualBundledTransition t0 = policy.getVisualComponentByMathReference("t0", VisualBundledTransition.class);
        VisualPlace p0 = policy.getVisualComponentByMathReference("p0", VisualPlace.class);
        VisualPlace p3 = policy.getVisualComponentByMathReference("p3", VisualPlace.class);
        policy.connectUndirected(p3, t0);

        policy.selectNone();
        policy.addToSelection(p0);
        policy.addToSelection(t0);
        VisualLocality locality = (VisualLocality) policy.groupSelection();
        Assertions.assertNotNull(locality);
        Assertions.assertEquals(1, policy.getVisualLocalities().size());
        WorkspaceEntry policyWe = PolicyTestUtils.createWork(policy, "locality");

        WorkspaceEntry petriWe = new PolicyToPetriConversionCommand().execute(policyWe);
        Petri petri = WorkspaceUtils.getAs(petriWe, Petri.class);
        Assertions.assertEquals(4, petri.getPlaces().size());
        Assertions.assertEquals(2, petri.getTransitions().size());
        Assertions.assertEquals(1, ConnectionUtils.getVisualReadArcs(WorkspaceUtils.getAs(petriWe, VisualPetri.class)).size());

        framework.closeWork(policyWe);
        framework.closeWork(petriWe);
    }

    @Test
    void testBundleTransitions() {
        Framework framework = Framework.getInstance();
        VisualPolicy policy = PolicyTestUtils.createParallelFlows();
        WorkspaceEntry we = PolicyTestUtils.createWork(policy, "flows");
        BundleTransitionTransformationCommand command = new BundleTransitionTransformationCommand();
        Assertions.assertEquals("Bundle transitions", command.getDisplayName());
        Assertions.assertTrue(command.isApplicableTo(we));

        // Concurrent transitions are put in one bundle
        command.execute(we);
        Assertions.assertEquals(1, policy.getVisualBundles().size());
        Bundle bundle = policy.getVisualBundles().iterator().next().getReferencedBundle();
        Assertions.assertEquals(2, bundle.getTransitions().size());

        // Repeated bundling gives the same result
        command.execute(we);
        Assertions.assertEquals(1, policy.getVisualBundles().size());
        Assertions.assertEquals(2, policy.getVisualBundles().iterator().next().getReferencedBundle().getTransitions().size());

        framework.closeWork(we);
    }

    @Test
    void testBundleTransitionsWithConflictAndSequence() {
        Framework framework = Framework.getInstance();
        // Sequential transitions are not concurrent and are not bundled
        VisualPolicy sequence = PolicyTestUtils.createCycle();
        WorkspaceEntry sequenceWe = PolicyTestUtils.createWork(sequence, "cycle");
        new BundleTransitionTransformationCommand().execute(sequenceWe);
        Assertions.assertTrue(sequence.getVisualBundles().isEmpty());

        // Transitions in conflict (same preset) are not bundled together
        VisualPolicy conflict = new VisualPolicy(new Policy());
        VisualPlace p0 = PolicyTestUtils.createPlace(conflict, "p0", 1, 0, 0);
        VisualBundledTransition t0 = PolicyTestUtils.createTransition(conflict, "t0", 2, -1);
        VisualBundledTransition t1 = PolicyTestUtils.createTransition(conflict, "t1", 2, 1);
        PolicyTestUtils.connect(conflict, p0, t0);
        PolicyTestUtils.connect(conflict, p0, t1);
        WorkspaceEntry conflictWe = PolicyTestUtils.createWork(conflict, "conflict");
        new BundleTransitionTransformationCommand().execute(conflictWe);
        Assertions.assertTrue(conflict.getVisualBundles().isEmpty());

        // Existing bundles are discarded and recalculated
        VisualPolicy stale = PolicyTestUtils.createCycle();
        stale.bundleTransitions(stale.getVisualBundledTransitions());
        Assertions.assertEquals(1, stale.getVisualBundles().size());
        WorkspaceEntry staleWe = PolicyTestUtils.createWork(stale, "stale");
        new BundleTransitionTransformationCommand().execute(staleWe);
        Assertions.assertTrue(stale.getVisualBundles().isEmpty());

        framework.closeWork(sequenceWe);
        framework.closeWork(conflictWe);
        framework.closeWork(staleWe);
    }

    @Test
    void testDeadlockFreenessVerification() {
        Assumptions.assumeFalse(DesktopApi.getOs().isMac());
        MpsatVerificationSettings.setCommand(BackendUtils.getTemplateToolPath("UnfoldingTools", "mpsat"));
        Framework framework = Framework.getInstance();
        DeadlockFreenessVerificationCommand command = new DeadlockFreenessVerificationCommand();
        Assertions.assertEquals("Deadlock with bundles [MPSat]", command.getDisplayName());

        WorkspaceEntry cycleWe = PolicyTestUtils.createWork(PolicyTestUtils.createCycle(), "cycle");
        Assertions.assertTrue(command.isApplicableTo(cycleWe));
        Assertions.assertTrue(command.execute(cycleWe));

        // Both transitions are enabled, but each of them is bundled with a never enabled one
        VisualPolicy blocked = new VisualPolicy(new Policy());
        VisualPlace p0 = PolicyTestUtils.createPlace(blocked, "p0", 1, 0, 0);
        VisualPlace p1 = PolicyTestUtils.createPlace(blocked, "p1", 0, 4, 0);
        VisualBundledTransition t0 = PolicyTestUtils.createTransition(blocked, "t0", 2, 0);
        PolicyTestUtils.connect(blocked, p0, t0);
        PolicyTestUtils.connect(blocked, t0, p1);
        WorkspaceEntry deadlockWe = PolicyTestUtils.createWork(blocked, "deadlock");
        Assertions.assertFalse(command.execute(deadlockWe));

        // The bundle with a never enabled transition cannot fire
        VisualPolicy bundled = PolicyTestUtils.createCycle();
        VisualPlace p2 = PolicyTestUtils.createPlace(bundled, "p2", 0, 8, 0);
        VisualBundledTransition t2 = PolicyTestUtils.createTransition(bundled, "t2", 6, 0);
        PolicyTestUtils.connect(bundled, p2, t2);
        bundled.bundleTransitions(List.of(
                bundled.getVisualComponentByMathReference("t0", VisualBundledTransition.class), t2));

        WorkspaceEntry bundledWe = PolicyTestUtils.createWork(bundled, "bundled");
        Assertions.assertFalse(command.execute(bundledWe));

        // Not applicable to plain Petri net
        WorkspaceEntry petriWe = createPetriWork("petri");
        Assertions.assertNull(command.execute(petriWe));

        framework.closeWork(cycleWe);
        framework.closeWork(deadlockWe);
        framework.closeWork(bundledWe);
        framework.closeWork(petriWe);
    }

}
