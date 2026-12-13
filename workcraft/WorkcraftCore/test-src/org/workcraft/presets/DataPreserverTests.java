package org.workcraft.presets;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.workcraft.workspace.WorkspaceEntry;

class DataPreserverTests {

    private static final String KEY = "data";

    @Test
    void testSaveData() {
        WorkspaceEntry we = new WorkspaceEntry();
        DataPreserver<String> preserver = new DataPreserver<>(we, KEY, new TextDataSerialiser());
        preserver.saveData("text");
        Assertions.assertTrue(we.isChanged());
        Assertions.assertEquals("text", preserver.loadData());

        we.setChanged(false);
        preserver.saveData("text");
        Assertions.assertFalse(we.isChanged());

        preserver.saveData(null);
        Assertions.assertTrue(we.isChanged());
        Assertions.assertNull(we.getResource(KEY));
        Assertions.assertNull(preserver.loadData());

        we.setChanged(false);
        preserver.clearData();
        Assertions.assertFalse(we.isChanged());
    }

}
