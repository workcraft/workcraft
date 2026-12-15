package org.workcraft.plugins.policy;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.workcraft.Framework;
import org.workcraft.dom.visual.DrawRequest;
import org.workcraft.dom.visual.VisualModel;
import org.workcraft.dom.visual.VisualNode;
import org.workcraft.exceptions.VisualModelInstantiationException;
import org.workcraft.gui.properties.PropertyDescriptor;
import org.workcraft.gui.tools.Decoration;
import org.workcraft.plugins.builtin.settings.VisualCommonSettings;
import org.workcraft.plugins.petri.Petri;
import org.workcraft.plugins.petri.VisualPlace;
import org.workcraft.plugins.petri.VisualTransition;
import org.workcraft.plugins.policy.converters.PolicyToPetriConverter;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

class PolicyModelTests {

    @BeforeAll
    static void init() {
        Framework framework = Framework.getInstance();
        framework.init();
        framework.resetConfig();
    }

    @SuppressWarnings("unchecked")
    private static void setValue(PropertyDescriptor<?> property, Object value) {
        ((PropertyDescriptor<Object>) property).setValue(value);
    }

    private static PropertyDescriptor<?> getProperty(VisualPolicy policy, Object node, String name) {
        return policy.getProperties((VisualNode) node).getDescriptors().stream()
                .filter(p -> p.getName().equals(name)).findFirst().orElseThrow();
    }

    @Test
    void testBundles() {
        Policy policy = new Policy();
        BundledTransition t0 = policy.createNode("t0", null, BundledTransition.class);
        BundledTransition t1 = policy.createNode("t1", null, BundledTransition.class);
        BundledTransition t2 = policy.createNode("t2", null, BundledTransition.class);
        Assertions.assertInstanceOf(Locality.class, policy.getRoot());

        policy.bundleTransitions(null);
        policy.bundleTransitions(List.of());
        Assertions.assertTrue(policy.getBundles().isEmpty());

        policy.bundleTransitions(List.of(t0, t1));
        policy.bundleTransitions(List.of(t1, t2));
        Assertions.assertEquals(2, policy.getBundles().size());
        Assertions.assertEquals(1, policy.getBundlesOfTransition(t0).size());
        Assertions.assertEquals(2, policy.getBundlesOfTransition(t1).size());

        Bundle bundle = policy.getBundlesOfTransition(t0).iterator().next();
        Assertions.assertTrue(bundle.contains(t0));
        Assertions.assertFalse(bundle.isEmpty());
        Assertions.assertEquals(Set.of("t0", "t1"), Set.of(policy.getTransitionsOfBundleAsString(bundle).split(", ")));

        // Null transition is ignored, removal of an absent transition has no effect
        bundle.add(null);
        bundle.remove(t2);
        Assertions.assertEquals(2, bundle.getTransitions().size());

        // Empty bundle is removed on unbundling of its last transition
        policy.unbundleTransition(t0);
        Assertions.assertEquals(2, policy.getBundles().size());
        policy.unbundleTransition(t1);
        Assertions.assertEquals(1, policy.getBundles().size());
        Assertions.assertEquals(1, policy.getBundlesOfTransition(t2).size());
        Assertions.assertTrue(policy.getBundlesOfTransition(t1).isEmpty());

        // Removal of a transition removes it from its bundles
        policy.remove(t2);
        Assertions.assertTrue(policy.getBundles().stream().allMatch(Bundle::isEmpty));
    }

    @Test
    void testLocalityCreationSplitsBundles() {
        Policy policy = new Policy();
        BundledTransition t0 = policy.createNode("t0", null, BundledTransition.class);
        BundledTransition t1 = policy.createNode("t1", null, BundledTransition.class);
        policy.bundleTransitions(List.of(t0, t1));

        Locality locality = policy.createLocality(new ArrayList<>(List.of(t0)), (Locality) policy.getRoot());
        Assertions.assertSame(locality, t0.getParent());
        Assertions.assertSame(policy.getRoot(), t1.getParent());

        // The bundle spanning both localities is split into one bundle per locality
        Assertions.assertEquals(2, policy.getBundles().size());
        Assertions.assertEquals(1, policy.getBundlesOfTransition(t0).size());
        Assertions.assertEquals(1, policy.getBundlesOfTransition(t1).size());
        Assertions.assertNotEquals(policy.getBundlesOfTransition(t0), policy.getBundlesOfTransition(t1));
    }

    @Test
    void testVisualBundles() {
        VisualPolicy policy = PolicyTestUtils.createParallelFlows();
        VisualBundledTransition t0 = policy.getVisualComponentByMathReference("t0", VisualBundledTransition.class);
        VisualBundledTransition t1 = policy.getVisualComponentByMathReference("t1", VisualBundledTransition.class);

        policy.bundleTransitions(null);
        policy.bundleTransitions(List.of());
        Assertions.assertTrue(policy.getVisualBundles().isEmpty());

        VisualBundle named = policy.createVisualBundle("bnd");
        Assertions.assertEquals("bnd", policy.getMathModel().getName(named.getReferencedBundle()));
        policy.setTransitionsOfBundleAsString(named, "t0, t1, nothing");
        Assertions.assertEquals(2, policy.getTransitionsOfBundle(named).size());
        Assertions.assertEquals(Set.of("t0", "t1"), Set.of(policy.getTransitionsOfBundleAsString(named).split(", ")));
        Assertions.assertEquals("bnd", policy.getBundlesOfTransitionAsString(t0));
        Assertions.assertSame(named, policy.getBundlesOfTransition(t1).iterator().next());
        Assertions.assertTrue(policy.getBundlesOfTransition(null).isEmpty());

        policy.setTransitionsOfBundleAsString(named, "t1");
        Assertions.assertTrue(policy.getBundlesOfTransition(t0).isEmpty());

        // Setting bundles of a transition creates the missing bundles and drops the empty ones
        policy.setBundlesOfTransitionAsString(t1, "x, y");
        Assertions.assertEquals(2, policy.getVisualBundles().size());
        Assertions.assertEquals(2, policy.getBundlesOfTransition(t1).size());
        Assertions.assertNull(policy.getMathModel().getNodeByReference("bnd"));

        policy.unbundleTransitions(List.of(t1));
        Assertions.assertTrue(policy.getVisualBundles().isEmpty());
        Assertions.assertTrue(policy.getMathModel().getBundles().isEmpty());
    }

    @Test
    void testGroupAndUngroup() {
        VisualPolicy policy = PolicyTestUtils.createParallelFlows();
        VisualBundledTransition t0 = policy.getVisualComponentByMathReference("t0", VisualBundledTransition.class);
        VisualBundledTransition t1 = policy.getVisualComponentByMathReference("t1", VisualBundledTransition.class);
        VisualPlace p0 = policy.getVisualComponentByMathReference("p0", VisualPlace.class);
        VisualPlace p1 = policy.getVisualComponentByMathReference("p1", VisualPlace.class);
        policy.bundleTransitions(List.of(t0, t1));

        policy.selectNone();
        Assertions.assertNull(policy.groupSelection());

        policy.selectNone();
        policy.addToSelection(p0);
        policy.addToSelection(t0);
        policy.addToSelection(p1);
        VisualLocality locality = (VisualLocality) policy.groupSelection();
        Assertions.assertEquals(1, policy.getVisualLocalities().size());
        Assertions.assertSame(locality.getLocality(), t0.getReferencedComponent().getParent());
        Assertions.assertSame(policy.getMathModel().getRoot(), t1.getReferencedComponent().getParent());
        // Connections inside the new locality are moved into it
        Assertions.assertEquals(2, policy.getConnections(t0).size());
        Assertions.assertTrue(locality.getChildren().size() >= 5);
        // Bundle is split, and each part has a visual bundle
        Assertions.assertEquals(2, policy.getMathModel().getBundles().size());
        Assertions.assertEquals(2, policy.getVisualBundles().size());

        policy.selectNone();
        policy.addToSelection(locality);
        policy.ungroupSelection();
        Assertions.assertTrue(policy.getVisualLocalities().isEmpty());
        Assertions.assertSame(policy.getMathModel().getRoot(), t0.getReferencedComponent().getParent());
    }

    @Test
    void testProperties() {
        VisualPolicy policy = PolicyTestUtils.createParallelFlows();
        VisualBundledTransition t0 = policy.getVisualComponentByMathReference("t0", VisualBundledTransition.class);
        VisualBundledTransition t1 = policy.getVisualComponentByMathReference("t1", VisualBundledTransition.class);
        policy.bundleTransitions(List.of(t0, t1));
        VisualBundle bundle = policy.getVisualBundles().iterator().next();
        String name = policy.getMathModel().getName(bundle.getReferencedBundle());

        PropertyDescriptor<?> transitionBundles = getProperty(policy, t0, "Bundles");
        Assertions.assertEquals(name, transitionBundles.getValue());

        PropertyDescriptor<?> bundleName = policy.getProperties(null).getDescriptors().stream()
                .filter(p -> p.getName().equals(name + " name")).findFirst().orElseThrow();

        Assertions.assertEquals(name, bundleName.getValue());
        setValue(bundleName, "renamed");
        Assertions.assertEquals("renamed", policy.getMathModel().getName(bundle.getReferencedBundle()));

        PropertyDescriptor<?> bundleColor = policy.getProperties(null).getDescriptors().stream()
                .filter(p -> p.getName().equals("renamed color")).findFirst().orElseThrow();

        setValue(bundleColor, Color.MAGENTA);
        Assertions.assertEquals(Color.MAGENTA, bundle.getColor());
        Assertions.assertEquals(Color.MAGENTA, bundleColor.getValue());

        PropertyDescriptor<?> bundleTransitions = policy.getProperties(null).getDescriptors().stream()
                .filter(p -> p.getName().equals("renamed transitions")).findFirst().orElseThrow();

        setValue(bundleTransitions, "t0");
        Assertions.assertEquals("t0", bundleTransitions.getValue());
        Assertions.assertEquals(1, bundle.getReferencedBundle().getTransitions().size());
    }

    @Test
    void testDraw() {
        VisualPolicy policy = PolicyTestUtils.createParallelFlows();
        VisualBundledTransition t0 = policy.getVisualComponentByMathReference("t0", VisualBundledTransition.class);
        VisualBundledTransition t1 = policy.getVisualComponentByMathReference("t1", VisualBundledTransition.class);
        BufferedImage image = new BufferedImage(100, 100, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        DrawRequest request = new DrawRequest() {
            @Override
            public Graphics2D getGraphics() {
                return graphics;
            }

            @Override
            public Decoration getDecoration() {
                return Decoration.Empty.INSTANCE;
            }

            @Override
            public VisualModel getModel() {
                return policy;
            }
        };

        // Unbundled transition is filled with the default colour
        t0.draw(request);
        Assertions.assertEquals(VisualCommonSettings.getFillColor(), t0.getFillColor());

        policy.bundleTransitions(List.of(t0, t1));
        VisualBundle bundle = policy.getVisualBundles().iterator().next();
        t0.draw(request);
        bundle.draw(request);
        Assertions.assertFalse(bundle.hitTest(new Point2D.Double()));
        Assertions.assertEquals(1, bundle.getMathReferences().size());

        // Spanning tree is rebuilt after a change in the model
        bundle.invalidateSpanningTree();
        bundle.draw(request);
        t0.setPosition(new Point2D.Double(8, 8));
        bundle.draw(request);
        graphics.dispose();
    }

    @Test
    void testDescriptors() throws VisualModelInstantiationException {
        PolicyDescriptor descriptor = new PolicyDescriptor();
        Assertions.assertEquals("Policy Net", descriptor.getDisplayName());
        Assertions.assertNotNull(descriptor.createMathModel());

        VisualPolicy policy = descriptor.getVisualModelDescriptor().create(new Policy());
        Assertions.assertInstanceOf(VisualLocality.class, policy.getRoot());
        Assertions.assertThrows(VisualModelInstantiationException.class,
                () -> descriptor.getVisualModelDescriptor().create(new Petri()));
    }

    @Test
    void testPolicyToPetriRelations() {
        VisualPolicy policy = PolicyTestUtils.createParallelFlows();
        VisualBundledTransition t0 = policy.getVisualComponentByMathReference("t0", VisualBundledTransition.class);
        VisualBundledTransition t1 = policy.getVisualComponentByMathReference("t1", VisualBundledTransition.class);
        VisualPlace p0 = policy.getVisualComponentByMathReference("p0", VisualPlace.class);
        policy.bundleTransitions(List.of(t1));

        PolicyToPetriConverter converter = new PolicyToPetriConverter(policy);
        Assertions.assertSame(policy, converter.getPolicyNet());
        VisualPlace place = converter.getRelatedPlace(p0);
        Assertions.assertNotNull(place);
        Assertions.assertTrue(converter.isRelated(p0, place));
        Assertions.assertTrue(converter.isRelated(p0, place.getReferencedComponent()));
        Assertions.assertFalse(converter.isRelated(p0, converter.getRelatedPlace(
                policy.getVisualComponentByMathReference("p1", VisualPlace.class))));

        // Unbundled transition is related to its copy, bundled one to the transition of its bundle
        Assertions.assertEquals(1, converter.getRelatedTransitions(t0).size());
        Assertions.assertEquals(1, converter.getRelatedTransitions(t1).size());
        VisualTransition copy = converter.getRelatedTransitions(t0).iterator().next();
        VisualTransition bundleCopy = converter.getRelatedTransitions(t1).iterator().next();
        Assertions.assertNotSame(copy, bundleCopy);
        Assertions.assertTrue(converter.isRelated(t0, copy));
        Assertions.assertTrue(converter.isRelated(t1, bundleCopy.getReferencedComponent()));
        Assertions.assertFalse(converter.isRelated(t0, bundleCopy));
        Assertions.assertFalse(converter.isRelated(copy, copy));
    }

}
