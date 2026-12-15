package org.workcraft.plugins.policy;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.w3c.dom.Element;
import org.workcraft.Framework;
import org.workcraft.dom.Node;
import org.workcraft.exceptions.DeserialisationException;
import org.workcraft.exceptions.SerialisationException;
import org.workcraft.dom.visual.connections.VisualConnection;
import org.workcraft.plugins.petri.VisualPlace;
import org.workcraft.plugins.policy.serialisation.BundleSerialiser;
import org.workcraft.utils.Hierarchy;
import org.workcraft.utils.WorkUtils;
import org.workcraft.utils.WorkspaceUtils;
import org.workcraft.utils.XmlUtils;
import org.workcraft.workspace.ModelEntry;
import org.workcraft.workspace.WorkspaceEntry;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

class PolicySaveLoadTests {

    @BeforeAll
    static void init() {
        Framework framework = Framework.getInstance();
        framework.init();
        framework.resetConfig();
    }

    @Test
    void testSaveLoadRoundTrip(@TempDir Path tempDir) throws SerialisationException, DeserialisationException {
        Framework framework = Framework.getInstance();
        VisualPolicy src = PolicyTestUtils.createParallelFlows();
        VisualBundledTransition t0 = src.getVisualComponentByMathReference("t0", VisualBundledTransition.class);
        VisualBundledTransition t1 = src.getVisualComponentByMathReference("t1", VisualBundledTransition.class);
        VisualPlace p0 = src.getVisualComponentByMathReference("p0", VisualPlace.class);
        VisualPlace p1 = src.getVisualComponentByMathReference("p1", VisualPlace.class);
        src.bundleTransitions(List.of(t0, t1));
        src.selectNone();
        src.addToSelection(p0);
        src.addToSelection(t0);
        src.addToSelection(p1);
        VisualLocality srcLocality = (VisualLocality) src.groupSelection();
        int srcLocalityConnections = Hierarchy.getChildrenOfType(srcLocality, VisualConnection.class).size();
        WorkspaceEntry srcWe = PolicyTestUtils.createWork(src, "round-trip");

        File file = tempDir.resolve("round-trip.policy.work").toFile();
        framework.saveWork(srcWe, file);
        ModelEntry dstMe = WorkUtils.loadModel(file);

        Policy srcPolicy = WorkspaceUtils.getAs(srcWe, Policy.class);
        Policy dstPolicy = dstMe.getAs(Policy.class);
        Assertions.assertEquals(4, dstPolicy.getPlaces().size());
        Assertions.assertEquals(2, dstPolicy.getTransitions().size());
        Assertions.assertEquals(2, dstPolicy.getBundles().size());
        Assertions.assertEquals(describeBundles(srcPolicy), describeBundles(dstPolicy));

        VisualPolicy dst = dstMe.getAs(VisualPolicy.class);
        Assertions.assertEquals(1, dst.getVisualLocalities().size());
        Assertions.assertEquals(2, dst.getVisualBundles().size());
        VisualLocality locality = dst.getVisualLocalities().iterator().next();

        // Reference of a node in a locality includes the locality name after load, but not before save
        Assertions.assertEquals(Set.of("t0", "t1"), srcPolicy.getTransitions().stream()
                .map(srcPolicy::getNodeReference).collect(Collectors.toSet()));

        Assertions.assertEquals(Set.of("@l0.t0", "t1"), dstPolicy.getTransitions().stream()
                .map(dstPolicy::getNodeReference).collect(Collectors.toSet()));

        Assertions.assertSame(locality.getLocality(), dstPolicy.getNodeByReference("@l0.t0").getParent());
        Assertions.assertSame(dstPolicy.getRoot(), dstPolicy.getNodeByReference("t1").getParent());
        Assertions.assertEquals(4, Hierarchy.getDescendantsOfType(dst.getRoot(), VisualConnection.class).size());
        Assertions.assertEquals(srcLocalityConnections, Hierarchy.getChildrenOfType(locality, VisualConnection.class).size());

        framework.closeWork(srcWe);
    }

    // Saved in the order of bundling, so that saving after a load keeps the file and the model hash unchanged
    @Test
    void testBundleTransitionsInInsertionOrder() {
        Policy policy = new Policy();
        List<BundledTransition> transitions = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            transitions.add(policy.createNode("t" + i, null, BundledTransition.class));
        }
        Bundle bundle = policy.createBundle();
        transitions.reversed().forEach(bundle::add);
        Element element = XmlUtils.createDocument().createElement("node");
        new BundleSerialiser().serialise(element, bundle, obj -> policy.getNodeReference((Node) obj), null, null);

        Assertions.assertEquals("t7, t6, t5, t4, t3, t2, t1, t0", element.getAttribute("transitions"));
    }

    private Set<String> describeBundles(Policy policy) {
        return policy.getBundles().stream().map(policy::getTransitionsOfBundleAsString).collect(Collectors.toSet());
    }

}
