package org.workcraft.plugins.fsm;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.workcraft.Framework;
import org.workcraft.dom.visual.DrawRequest;
import org.workcraft.dom.visual.Positioning;
import org.workcraft.dom.visual.VisualModel;
import org.workcraft.exceptions.VisualModelInstantiationException;
import org.workcraft.gui.tools.Decoration;
import org.workcraft.plugins.fsm.converters.FsmToPetriConverter;
import org.workcraft.plugins.graph.Graph;
import org.workcraft.plugins.petri.VisualPlace;
import org.workcraft.plugins.petri.VisualTransition;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;

class FsmVisualTests {

    @BeforeAll
    static void init() {
        Framework framework = Framework.getInstance();
        framework.init();
        framework.resetConfig();
    }

    private static DrawRequest createDrawRequest(VisualModel model, Graphics2D graphics) {
        return new DrawRequest() {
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
                return model;
            }
        };
    }

    @Test
    void testDraw() {
        VisualFsm fsm = FsmTestUtils.createCycle();
        VisualState s0 = fsm.getVisualComponentByMathReference("s0", VisualState.class);
        VisualState s1 = fsm.getVisualComponentByMathReference("s1", VisualState.class);
        s1.getReferencedComponent().setFinal(true);
        VisualEvent epsilon = FsmTestUtils.connect(fsm, s0, s1, null);
        VisualEvent labelled = fsm.getVisualEvents().stream()
                .filter(e -> e.getReferencedConnection().getSymbol() != null).findFirst().orElseThrow();

        BufferedImage image = new BufferedImage(100, 100, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        DrawRequest request = createDrawRequest(fsm, graphics);

        for (Positioning positioning : new Positioning[]{Positioning.TOP, Positioning.CENTER}) {
            s0.setInitialMarkerPositioning(positioning);
            s0.draw(request);
            Assertions.assertNotNull(s0.getBoundingBoxInLocalSpace());
        }
        s1.draw(request);
        epsilon.draw(request);
        labelled.draw(request);
        graphics.dispose();

        Assertions.assertEquals(VisualEvent.EPSILON_SYMBOL, epsilon.getLabel(request));
        Assertions.assertEquals(fsm.getMathName(labelled.getReferencedConnection().getSymbol()), labelled.getLabel(request));
        Assertions.assertTrue(labelled.getBoundingBox().getWidth() > 0);
    }

    @Test
    void testStateHitTestAndMarkers() {
        VisualFsm fsm = FsmTestUtils.createCycle();
        VisualState s0 = fsm.getVisualComponentByMathReference("s0", VisualState.class);
        VisualState s1 = fsm.getVisualComponentByMathReference("s1", VisualState.class);
        Assertions.assertTrue(s0.hitTestInLocalSpace(new Point2D.Double(0.1, 0.1)));
        Assertions.assertFalse(s0.hitTestInLocalSpace(new Point2D.Double(2.0, 2.0)));

        // Initial marker enlarges the bounding box, final marker does not exceed the state
        double plain = s1.getBoundingBoxInLocalSpace().getHeight();
        Assertions.assertTrue(s0.getBoundingBoxInLocalSpace().getHeight() > plain);
        s1.getReferencedComponent().setFinal(true);
        Assertions.assertTrue(s1.getBoundingBoxInLocalSpace().getHeight() >= plain);

        Assertions.assertEquals(Positioning.TOP, s0.getInitialMarkerPositioning());
        s0.rotateClockwise();
        Assertions.assertEquals(Positioning.RIGHT, s0.getInitialMarkerPositioning());
        s0.rotateCounterclockwise();
        Assertions.assertEquals(Positioning.TOP, s0.getInitialMarkerPositioning());
        s0.flipVertical();
        Assertions.assertEquals(Positioning.BOTTOM, s0.getInitialMarkerPositioning());
        s0.flipHorizontal();
        Assertions.assertEquals(Positioning.BOTTOM, s0.getInitialMarkerPositioning());
        s0.setInitialMarkerPositioning(Positioning.LEFT);
        s0.flipHorizontal();
        Assertions.assertEquals(Positioning.RIGHT, s0.getInitialMarkerPositioning());
    }

    @Test
    void testStateStyle() {
        VisualFsm fsm = FsmTestUtils.createCycle();
        VisualState s0 = fsm.getVisualComponentByMathReference("s0", VisualState.class);
        VisualState s1 = fsm.getVisualComponentByMathReference("s1", VisualState.class);
        VisualState s2 = fsm.getVisualComponentByMathReference("s2", VisualState.class);
        s1.getReferencedComponent().setFinal(true);
        s1.setInitialMarkerPositioning(Positioning.LEFT);

        s2.copyStyle(s1);
        Assertions.assertTrue(s2.getReferencedComponent().isFinal());
        Assertions.assertEquals(Positioning.LEFT, s2.getInitialMarkerPositioning());

        VisualState mixed = FsmTestUtils.createState(fsm, "mixed", 8, 8);
        mixed.mixStyle(s0, s1, s2);
        Assertions.assertTrue(mixed.getReferencedComponent().isFinal());
        Assertions.assertTrue(mixed.getReferencedComponent().isInitial());
        Assertions.assertEquals(Positioning.LEFT, mixed.getInitialMarkerPositioning());
    }

    @Test
    void testEventStyle() {
        VisualFsm fsm = FsmTestUtils.createCycle();
        VisualState s0 = fsm.getVisualComponentByMathReference("s0", VisualState.class);
        VisualEvent first = FsmTestUtils.connect(fsm, s0, s0, null);
        VisualEvent second = FsmTestUtils.connect(fsm, s0, s0, null);
        first.setLabelColor(Color.BLUE);
        second.copyStyle(first);
        Assertions.assertEquals(Color.BLUE, second.getLabelColor());
        Assertions.assertTrue(second.getLabelVisibility());
        Assertions.assertNull(second.getReferencedConnection().getSymbol());
    }

    @Test
    void testFsmToPetriRelations() {
        VisualFsm fsm = FsmTestUtils.createCycle();
        VisualState s0 = fsm.getVisualComponentByMathReference("s0", VisualState.class);
        VisualState s1 = fsm.getVisualComponentByMathReference("s1", VisualState.class);
        VisualEvent event = fsm.getVisualEvents().stream()
                .filter(e -> e.getFirst() == s0).findFirst().orElseThrow();

        FsmToPetriConverter converter = new FsmToPetriConverter(fsm);
        Assertions.assertSame(fsm, converter.getSrcModel());
        VisualPlace place = converter.getRelatedPlace(s0);
        VisualTransition transition = converter.getRelatedTransition(event);
        Assertions.assertNotNull(place);
        Assertions.assertNotNull(transition);
        Assertions.assertEquals("a", transition.getLabel());
        Assertions.assertEquals("a", converter.getSymbol(converter.getDstModel().getMathName(transition)));

        Assertions.assertTrue(converter.isRelated(s0, place));
        Assertions.assertTrue(converter.isRelated(s0, place.getReferencedComponent()));
        Assertions.assertFalse(converter.isRelated(s1, place));
        Assertions.assertTrue(converter.isRelated(event, transition));
        Assertions.assertTrue(converter.isRelated(event, transition.getReferencedComponent()));
        Assertions.assertFalse(converter.isRelated(event, place));
        Assertions.assertFalse(converter.isRelated(place, place));
    }

    @Test
    void testDescriptors() throws VisualModelInstantiationException {
        FsmDescriptor descriptor = new FsmDescriptor();
        Assertions.assertEquals("Finite State Machine", descriptor.getDisplayName());
        Assertions.assertNotNull(descriptor.createMathModel());
        Assertions.assertNotNull(descriptor.getVisualModelDescriptor());
        VisualFsm fsm = descriptor.getVisualModelDescriptor().create(new Fsm());
        Assertions.assertNotNull(fsm.getRoot());
        Assertions.assertThrows(VisualModelInstantiationException.class,
                () -> descriptor.getVisualModelDescriptor().create(new Graph()));
    }

}
