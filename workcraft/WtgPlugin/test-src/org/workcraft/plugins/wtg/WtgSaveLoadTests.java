package org.workcraft.plugins.wtg;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.workcraft.Framework;
import org.workcraft.exceptions.DeserialisationException;
import org.workcraft.exceptions.SerialisationException;
import org.workcraft.plugins.dtd.Event;
import org.workcraft.utils.ModelHasher;
import org.workcraft.utils.PackageUtils;
import org.workcraft.utils.WorkUtils;
import org.workcraft.workspace.ModelEntry;
import org.workcraft.workspace.WorkspaceEntry;

import java.io.File;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

class WtgSaveLoadTests {

    @BeforeAll
    static void init() {
        final Framework framework = Framework.getInstance();
        framework.init();
    }

    @Test
    void testEventReferencesAfterSaveAndLoad(@TempDir Path tempDir)
            throws DeserialisationException, SerialisationException, URISyntaxException {

        String workName = PackageUtils.getPackagePath(getClass(), "dlatch.wtg.work");
        URL url = ClassLoader.getSystemClassLoader().getResource(workName);
        Framework framework = Framework.getInstance();
        WorkspaceEntry we = framework.loadWork(new File(url.toURI()));
        Wtg wtg = we.getModelEntry().getAs(Wtg.class);
        Event event = (Event) wtg.getNodeByReference("w0.@t0");
        Assertions.assertEquals("CLK", wtg.getName(event.getSignal()));
        Assertions.assertEquals("w0.@t0", wtg.getNodeReference(event));
        Set<String> refs = getEventReferences(wtg);

        File file = tempDir.resolve("dlatch.wtg.work").toFile();
        framework.saveWork(we, file);
        ModelEntry me = WorkUtils.loadModel(file);
        Wtg reloadedWtg = me.getAs(Wtg.class);
        Assertions.assertEquals(refs, getEventReferences(reloadedWtg));
        Assertions.assertEquals(ModelHasher.getMathHash(we.getModelEntry()), ModelHasher.getMathHash(me));

        framework.closeWork(we);
    }

    private Set<String> getEventReferences(Wtg wtg) {
        Set<String> result = new HashSet<>();
        for (Event event : wtg.getEvents(null)) {
            String ref = wtg.getNodeReference(event);
            Assertions.assertSame(event, wtg.getNodeByReference(ref));
            result.add(ref);
        }
        return result;
    }

}
