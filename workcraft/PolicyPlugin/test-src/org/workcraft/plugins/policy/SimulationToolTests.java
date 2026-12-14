package org.workcraft.plugins.policy;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.workcraft.Framework;
import org.workcraft.exceptions.InvalidConnectionException;
import org.workcraft.plugins.petri.VisualPlace;
import org.workcraft.plugins.policy.tools.PolicySimulationTool;
import org.workcraft.workspace.ModelEntry;
import org.workcraft.workspace.WorkspaceEntry;

import java.util.List;

class SimulationToolTests {

    @BeforeAll
    static void init() {
        Framework.getInstance().init();
    }

    private VisualLocality createLocality(VisualPolicy policy, int tokens) throws InvalidConnectionException {
        VisualPlace place = policy.createPlace(null, null);
        place.getReferencedComponent().setTokens(tokens);
        BundledTransition transition = policy.getMathModel().createNode(null, null, BundledTransition.class);
        VisualBundledTransition visualTransition = policy.createVisualComponent(transition, VisualBundledTransition.class);
        policy.connect(place, visualTransition);
        policy.select(List.of(place, visualTransition));
        return (VisualLocality) policy.groupSelection();
    }

    private PolicySimulationTool createTool(VisualPolicy policy) {
        WorkspaceEntry we = Framework.getInstance().createWork(new ModelEntry(new PolicyDescriptor(), policy), null);
        PolicySimulationTool tool = new PolicySimulationTool();
        tool.generateUnderlyingModel(we);
        return tool;
    }

    @Test
    void testLocalityExcitation() throws InvalidConnectionException {
        VisualPolicy policy = new VisualPolicy(new Policy());
        VisualLocality excitedLocality = createLocality(policy, 1);
        VisualLocality notExcitedLocality = createLocality(policy, 0);
        PolicySimulationTool tool = createTool(policy);

        Assertions.assertTrue(tool.isContainerExcited(policy, excitedLocality));
        Assertions.assertFalse(tool.isContainerExcited(policy, notExcitedLocality));
    }

    @Test
    void testNestedLocalityExcitation() throws InvalidConnectionException {
        VisualPolicy policy = new VisualPolicy(new Policy());
        VisualLocality innerLocality = createLocality(policy, 1);
        policy.select(innerLocality);
        VisualLocality outerLocality = (VisualLocality) policy.groupSelection();
        PolicySimulationTool tool = createTool(policy);

        Assertions.assertTrue(tool.isContainerExcited(policy, innerLocality));
        Assertions.assertTrue(tool.isContainerExcited(policy, outerLocality));
    }

    @Test
    void testExcitationIsCached() throws InvalidConnectionException {
        VisualPolicy policy = new VisualPolicy(new Policy());
        VisualLocality locality = createLocality(policy, 1);
        PolicySimulationTool tool = createTool(policy);

        Assertions.assertTrue(tool.isContainerExcited(policy, locality));

        tool.getUnderlyingModel().getPlaces().forEach(place -> place.setTokens(0));
        Assertions.assertTrue(tool.getEnabledUnderlyingNodes().isEmpty());

        // The cached result is returned until it is cleared by a step or reset
        Assertions.assertTrue(tool.isContainerExcited(policy, locality));
    }

}
