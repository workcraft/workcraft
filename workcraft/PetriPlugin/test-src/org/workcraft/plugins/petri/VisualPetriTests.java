package org.workcraft.plugins.petri;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.workcraft.dom.Container;
import org.workcraft.dom.hierarchy.NamespaceHelper;
import org.workcraft.dom.visual.VisualPage;

class VisualPetriTests {

    @Test
    void testCreateInPage() {
        VisualPetri petri = new VisualPetri(new Petri());
        VisualPage page = petri.createVisualPage(petri.getRoot());
        Container mathPage = NamespaceHelper.getMathContainer(petri, page);
        VisualPlace place = petri.createPlace(null, page);
        VisualTransition transition = petri.createTransition(null, page);

        Assertions.assertSame(page, place.getParent());
        Assertions.assertSame(mathPage, place.getReferencedComponent().getParent());
        Assertions.assertSame(page, transition.getParent());
        Assertions.assertSame(mathPage, transition.getReferencedComponent().getParent());
    }

}
