package org.workcraft.plugins.petri;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.workcraft.Framework;
import org.workcraft.dom.Container;
import org.workcraft.dom.hierarchy.NamespaceHelper;
import org.workcraft.dom.visual.VisualGroup;
import org.workcraft.dom.visual.VisualPage;
import org.workcraft.exceptions.InvalidConnectionException;
import org.workcraft.plugins.petri.tools.PetriSimulationTool;
import org.workcraft.workspace.ModelEntry;
import org.workcraft.workspace.WorkspaceEntry;

class SimulationToolTests {

    @BeforeAll
    static void init() {
        Framework.getInstance().init();
    }

    private void createPlaceTransition(VisualPetri petri, Container container, int tokens)
            throws InvalidConnectionException {

        VisualPlace place = petri.createPlace(null, container);
        place.getReferencedComponent().setTokens(tokens);
        // VisualPetri.createTransition adds the visual node to the root, so add it to the container here
        Container mathContainer = NamespaceHelper.getMathContainer(petri, container);
        VisualTransition transition = new VisualTransition(petri.getMathModel().createTransition(null, mathContainer));
        container.add(transition);
        petri.connect(place, transition);
    }

    private PetriSimulationTool createTool(VisualPetri petri) {
        WorkspaceEntry we = Framework.getInstance().createWork(new ModelEntry(new PetriDescriptor(), petri), null);
        PetriSimulationTool tool = new PetriSimulationTool();
        tool.generateUnderlyingModel(we);
        return tool;
    }

    @Test
    void testPageExcitation() throws InvalidConnectionException {
        VisualPetri petri = new VisualPetri(new Petri());
        VisualPage enabledPage = petri.createVisualPage(petri.getRoot());
        createPlaceTransition(petri, enabledPage, 1);
        VisualPage disabledPage = petri.createVisualPage(petri.getRoot());
        createPlaceTransition(petri, disabledPage, 0);
        PetriSimulationTool tool = createTool(petri);

        Assertions.assertTrue(tool.isContainerExcited(petri, enabledPage));
        Assertions.assertFalse(tool.isContainerExcited(petri, disabledPage));
    }

    @Test
    void testGroupExcitation() throws InvalidConnectionException {
        VisualPetri petri = new VisualPetri(new Petri());
        VisualGroup enabledGroup = new VisualGroup();
        petri.getRoot().add(enabledGroup);
        createPlaceTransition(petri, enabledGroup, 1);
        VisualGroup disabledGroup = new VisualGroup();
        petri.getRoot().add(disabledGroup);
        createPlaceTransition(petri, disabledGroup, 0);
        PetriSimulationTool tool = createTool(petri);

        Assertions.assertTrue(tool.isContainerExcited(petri, enabledGroup));
        Assertions.assertFalse(tool.isContainerExcited(petri, disabledGroup));
    }

    @Test
    void testNestedPageExcitation() throws InvalidConnectionException {
        VisualPetri petri = new VisualPetri(new Petri());
        VisualPage outerPage = petri.createVisualPage(petri.getRoot());
        VisualPage innerPage = petri.createVisualPage(outerPage);
        createPlaceTransition(petri, innerPage, 1);
        PetriSimulationTool tool = createTool(petri);

        Assertions.assertTrue(tool.isContainerExcited(petri, innerPage));
        // Current behaviour: a nested page is a component, so it is not searched
        Assertions.assertFalse(tool.isContainerExcited(petri, outerPage));
    }

    @Test
    void testExcitationIsCached() throws InvalidConnectionException {
        VisualPetri petri = new VisualPetri(new Petri());
        VisualPage page = petri.createVisualPage(petri.getRoot());
        createPlaceTransition(petri, page, 1);
        PetriSimulationTool tool = createTool(petri);

        Assertions.assertTrue(tool.isContainerExcited(petri, page));

        tool.getUnderlyingModel().getPlaces().forEach(p -> p.setTokens(0));
        Assertions.assertTrue(tool.getEnabledUnderlyingNodes().isEmpty());

        // The cached result is returned until it is cleared by a step or reset
        Assertions.assertTrue(tool.isContainerExcited(petri, page));
    }

}
