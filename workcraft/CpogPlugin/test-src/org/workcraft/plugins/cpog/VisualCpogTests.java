package org.workcraft.plugins.cpog;

import java.awt.geom.Point2D;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Collection;
import java.util.List;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.workcraft.Framework;
import org.workcraft.dom.Container;
import org.workcraft.dom.hierarchy.NamespaceHelper;
import org.workcraft.dom.visual.VisualComponent;
import org.workcraft.dom.visual.VisualPage;
import org.workcraft.exceptions.DeserialisationException;
import org.workcraft.exceptions.SerialisationException;
import org.workcraft.plugins.cpog.tools.CpogSelectionTool;
import org.workcraft.utils.Hierarchy;
import org.workcraft.utils.WorkUtils;
import org.workcraft.workspace.ModelEntry;

class VisualCpogTests {

    @BeforeAll
    static void init() {
        Framework.getInstance().init();
    }

    private static void assertSameMathParent(VisualCpog cpog, VisualComponent component) {
        Container expected = NamespaceHelper.getMathContainer(cpog, (Container) component.getParent());
        Assertions.assertSame(expected, component.getReferencedComponent().getParent());
    }

    private static void assertConsistentHierarchy(VisualCpog cpog) {
        Collection<VisualComponent> components = Hierarchy.getDescendantsOfType(cpog.getRoot(), VisualComponent.class);
        Assertions.assertFalse(components.isEmpty());
        for (VisualComponent component : components) {
            assertSameMathParent(cpog, component);
        }
    }

    private static VisualScenarioPage getScenarioPage(Container container) {
        return Hierarchy.getChildrenOfType(container, VisualScenarioPage.class).iterator().next();
    }

    @Test
    void testCreateVertexInPage() {
        VisualCpog cpog = new VisualCpog(new Cpog());
        VisualPage page = cpog.createVisualPage(cpog.getRoot());
        VisualVertex vertex = cpog.createVisualVertex(page);

        Assertions.assertSame(page, vertex.getParent());
        assertSameMathParent(cpog, vertex);
    }

    @Test
    void testGroupScenarioPageSelection() throws SerialisationException, DeserialisationException {
        VisualCpog cpog = new VisualCpog(new Cpog());
        VisualVertex grouped = cpog.createVisualVertex(cpog.getRoot());
        cpog.createVisualVertex(cpog.getRoot());

        Assertions.assertNull(cpog.groupScenarioPageSelection("s"));

        cpog.select(grouped);
        VisualScenarioPage scenario = cpog.groupScenarioPageSelection("s");

        Assertions.assertSame(scenario, grouped.getParent());
        assertConsistentHierarchy(cpog);

        ByteArrayOutputStream os = new ByteArrayOutputStream();
        WorkUtils.saveModel(new ModelEntry(new CpogDescriptor(), cpog), List.of(), os);
        ModelEntry loaded = WorkUtils.loadModel(new ByteArrayInputStream(os.toByteArray()));
        VisualCpog loadedCpog = (VisualCpog) loaded.getVisualModel();

        Assertions.assertEquals("s", getScenarioPage(loadedCpog.getRoot()).getLabel());
        assertConsistentHierarchy(loadedCpog);
    }

    @Test
    void testGroupScenarioPageSelectionInScenario() {
        VisualCpog cpog = new VisualCpog(new Cpog());
        VisualScenarioPage scenario = cpog.createVisualScenarioPage();
        VisualVertex vertex = cpog.createVisualVertex(scenario);
        cpog.setCurrentLevel(scenario);
        cpog.select(vertex);

        Assertions.assertNull(cpog.groupScenarioPageSelection("s"));
        Assertions.assertSame(scenario, vertex.getParent());
    }

    @Test
    void testInsertEventLogInScenario() {
        VisualCpog cpog = new VisualCpog(new Cpog());
        VisualScenarioPage scenario = cpog.createVisualScenarioPage();
        cpog.setCurrentLevel(scenario);
        new CpogSelectionTool().insertEventLog(cpog, 0, new String[] {"a", "b"}, 0);

        Assertions.assertEquals(2, Hierarchy.getChildrenOfType(cpog.getRoot(), VisualScenarioPage.class).size());
        Assertions.assertTrue(Hierarchy.getChildrenOfType(scenario, VisualScenarioPage.class).isEmpty());
        assertConsistentHierarchy(cpog);
    }

    @Test
    void testInsertAsPage() {
        VisualCpog cpog = new VisualCpog(new Cpog());
        VisualVertex vertex = cpog.createVisualVertex(cpog.getRoot());
        cpog.select(vertex);
        VisualPage inserted = new CpogSelectionTool().insertAsPage(cpog, "g", new Point2D.Double(), null);

        Assertions.assertSame(cpog.getRoot(), inserted.getParent());
        Assertions.assertSame(inserted, vertex.getParent());
        assertConsistentHierarchy(cpog);
    }

}
