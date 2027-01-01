package org.workcraft.plugins.petri;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.workcraft.Framework;
import org.workcraft.dom.visual.VisualPage;
import org.workcraft.workspace.ModelEntry;
import org.workcraft.workspace.WorkspaceEntry;

class CopyTests {

    @BeforeAll
    static void init() {
        Framework.getInstance().init();
    }

    private WorkspaceEntry createUnchangedWork(VisualPetri petri) {
        WorkspaceEntry we = Framework.getInstance().createWork(new ModelEntry(new PetriDescriptor(), petri), null);
        we.setChanged(false);
        return we;
    }

    @Test
    void testCopyFromPage() {
        VisualPetri petri = new VisualPetri(new Petri());
        petri.createPlace("other", null);
        petri.select(petri.createPlace("copied", null));
        VisualPage page = petri.groupPageSelection();
        petri.setMathName(page, "page");
        WorkspaceEntry we = createUnchangedWork(petri);
        petri.setCurrentLevel(page);
        petri.selectAll();
        // Entering the page counts as a change
        we.setChanged(false);
        WorkspaceEntry targetWe = createUnchangedWork(new VisualPetri(new Petri()));

        we.copy();
        targetWe.paste();
        Petri model = (Petri) we.getModelEntry().getMathModel();
        Assertions.assertNotNull(model.getNodeByReference("other"));
        Assertions.assertNotNull(model.getNodeByReference("page.copied"));
        Assertions.assertFalse(we.isChanged());
        Petri targetModel = (Petri) targetWe.getModelEntry().getMathModel();
        Assertions.assertEquals(1, targetModel.getPlaces().size());
        Assertions.assertNotNull(targetModel.getNodeByReference("copied"));
        Framework.getInstance().closeWork(we);
        Framework.getInstance().closeWork(targetWe);
    }

    @Test
    void testFailedCopyRestoresModel() {
        VisualPetri petri = new VisualPetri(new Petri());
        petri.createPlace("other", null);
        VisualPlace copiedPlace = petri.createPlace("copied", null);
        WorkspaceEntry we = createUnchangedWork(petri);
        petri.select(copiedPlace);
        // Fail after the unselected place is deleted from the model
        petri.addObserver(event -> {
            if (petri.getMathModel().getNodeByReference("other") == null) {
                throw new IllegalStateException("Copy failure");
            }
        });

        Assertions.assertThrows(IllegalStateException.class, we::copy);
        Assertions.assertNotNull(we.getModelEntry().getMathModel().getNodeByReference("other"));
        Assertions.assertFalse(we.isChanged());
        Framework.getInstance().closeWork(we);
    }

}
