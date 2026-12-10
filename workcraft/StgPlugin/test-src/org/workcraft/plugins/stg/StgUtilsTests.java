package org.workcraft.plugins.stg;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.workcraft.Framework;
import org.workcraft.exceptions.DeserialisationException;
import org.workcraft.plugins.stg.utils.StgUtils;
import org.workcraft.utils.PackageUtils;
import org.workcraft.utils.WorkspaceUtils;
import org.workcraft.workspace.WorkspaceEntry;

import java.io.ByteArrayInputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.*;

class StgUtilsTests {

    @BeforeAll
    static void init() {
        final Framework framework = Framework.getInstance();
        framework.init();
    }

    @Test
    void testVmeInitialState() throws DeserialisationException {
        String workName = PackageUtils.getPackagePath(getClass(), "vme.stg.work");
        testInitialState(workName, 100, Collections.emptyList(), Collections.emptyList());
    }

    @Test
    void testBuckInitialState() throws DeserialisationException {
        String workName = PackageUtils.getPackagePath(getClass(), "buck.stg.work");
        testInitialState(workName, 100, Arrays.asList("gn", "gn_ack"), Collections.emptyList());
    }

    @Test
    void testChoice9InitialState() throws DeserialisationException {
        String workName = PackageUtils.getPackagePath(getClass(), "choice9.stg.work");
        testInitialState(workName, 1000, Collections.emptyList(), Collections.singletonList("out"));
    }

    private void testInitialState(String workName, int timeout,
            Collection<String> highSignals, Collection<String> undefinedSignals)
            throws DeserialisationException {

        Framework framework = Framework.getInstance();
        ClassLoader classLoader = ClassLoader.getSystemClassLoader();
        URL url = classLoader.getResource(workName);
        WorkspaceEntry we = framework.loadWork(url.getFile());
        Stg stg = WorkspaceUtils.getAs(we, Stg.class);

        Map<String, Boolean> expInitialState = new HashMap<>();
        stg.getSignalReferences().forEach(signalRef -> expInitialState.put(signalRef, false));
        highSignals.forEach(signalRef -> expInitialState.put(signalRef, true));
        undefinedSignals.forEach(expInitialState::remove);

        Map<String, Boolean> initialState = StgUtils.getInitialState(stg, timeout);
        Assertions.assertEquals(expInitialState, initialState);
    }

    @Test
    void testElementaryCycle() {
        // Signal a has two rising transitions and a read arc from b+, c uses implicit places, p1 of x is consumed by y
        String text = String.join("\n",
                ".inputs a b",
                ".outputs c",
                ".internal x y",
                ".graph",
                "p0 a+ a+/1",
                "a+ p1",
                "a+/1 p1",
                "p1 a- b+",
                "a- p0",
                "b+ p1 b-",
                "b- b+",
                "c+ c-",
                "c- c+",
                "x0 x+",
                "x+ x1",
                "x1 x- y+",
                "x- x0",
                "y+ y1",
                "y1 y-",
                "y- x1",
                ".marking {p0 <b-,b+> <c-,c+> x0}",
                ".end",
                "");

        Stg stg = StgUtils.importStg(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));
        Assertions.assertNotNull(stg);
        Assertions.assertTrue(StgUtils.isElementaryCycle(stg, "a"));
        Assertions.assertFalse(StgUtils.isElementaryCycle(stg, "b"));
        Assertions.assertTrue(StgUtils.isElementaryCycle(stg, "c"));
        Assertions.assertFalse(StgUtils.isElementaryCycle(stg, "x"));
        Assertions.assertFalse(StgUtils.isElementaryCycle(stg, "y"));
        Assertions.assertFalse(StgUtils.isElementaryCycle(stg, "z"));
    }

}
