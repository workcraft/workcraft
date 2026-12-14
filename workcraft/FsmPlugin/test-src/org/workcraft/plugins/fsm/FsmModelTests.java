package org.workcraft.plugins.fsm;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.workcraft.Framework;
import org.workcraft.dom.math.MathNode;
import org.workcraft.exceptions.ArgumentException;
import org.workcraft.exceptions.FormatException;
import org.workcraft.gui.properties.PropertyDescriptor;
import org.workcraft.gui.properties.TextAction;

import java.util.Collection;
import java.util.List;

class FsmModelTests {

    @BeforeAll
    static void init() {
        Framework.getInstance().init();
    }

    @SuppressWarnings("unchecked")
    private static void setValue(PropertyDescriptor<?> property, Object value) {
        ((PropertyDescriptor<Object>) property).setValue(value);
    }

    @Test
    void testCreateOrGetNodes() {
        Fsm fsm = new Fsm();
        State s0 = fsm.createState("s0");
        Assertions.assertSame(s0, fsm.getOrCreateState("s0"));
        State s1 = fsm.getOrCreateState("s1");
        Assertions.assertEquals(2, fsm.getStates().size());

        Symbol a = fsm.getOrCreateSymbol("a");
        Assertions.assertSame(a, fsm.getOrCreateSymbol("a"));
        Assertions.assertEquals(1, fsm.getSymbols().size());

        Assertions.assertThrows(ArgumentException.class, () -> fsm.getOrCreateState("a"));
        Assertions.assertThrows(ArgumentException.class, () -> fsm.getOrCreateSymbol("s1"));

        Event event = fsm.createEvent(s0, s1, a);
        Assertions.assertSame(s0, event.getFirst());
        Assertions.assertSame(s1, event.getSecond());
        Assertions.assertSame(a, event.getSymbol());
        Assertions.assertEquals(List.of(event), List.copyOf(fsm.getEvents()));
        Assertions.assertEquals(List.of(event), List.copyOf(fsm.getEvents(a)));
        Assertions.assertTrue(fsm.getEvents(null).isEmpty());
        Assertions.assertTrue(fsm.isDeterministicSymbol(a));
        Assertions.assertFalse(fsm.isDeterministicSymbol(null));
    }

    @Test
    void testInitialState() {
        Fsm fsm = new Fsm();
        Assertions.assertNull(fsm.getInitialState());

        State s0 = fsm.createState("s0");
        State s1 = fsm.createState("s1");
        State s2 = fsm.createState("s2");
        Assertions.assertNull(fsm.getInitialState());

        s1.setInitial(true);
        Assertions.assertSame(s1, fsm.getInitialState());

        // Only one state can be initial at a time
        s2.setInitial(true);
        Assertions.assertSame(s2, fsm.getInitialState());
        Assertions.assertFalse(s1.isInitial());

        // Removal of the initial state moves the property to another state
        fsm.remove(s2);
        Assertions.assertNotNull(fsm.getInitialState());
        Assertions.assertNotSame(s2, fsm.getInitialState());

        // Unsetting initial makes another state initial
        State initial = fsm.getInitialState();
        initial.setInitial(false);
        Assertions.assertNotNull(fsm.getInitialState());
        Assertions.assertNotSame(initial, fsm.getInitialState());
        Assertions.assertTrue(s0.isInitial() || s1.isInitial());
    }

    @Test
    void testFinalState() {
        State state = new State();
        Assertions.assertFalse(state.isFinal());
        state.setFinal(true);
        Assertions.assertTrue(state.isFinal());
        Assertions.assertFalse(state.setInitialQuiet(false));
        Assertions.assertTrue(state.setInitialQuiet(true));
        Assertions.assertTrue(state.isInitial());
    }

    @Test
    void testSymbolConsistency() {
        Fsm fsm = new Fsm();
        State s0 = fsm.createState("s0");
        State s1 = fsm.createState("s1");
        Symbol a = fsm.createSymbol("a");
        Symbol b = fsm.createSymbol("b");
        Event e1 = fsm.createEvent(s0, s1, a);
        Event e2 = fsm.createEvent(s1, s0, a);
        Event e3 = fsm.createEvent(s1, s1, b);
        Assertions.assertEquals(2, fsm.getSymbols().size());

        // Unused symbols are removed on change of event symbol
        e3.setSymbol(a);
        Assertions.assertEquals(List.of(a), List.copyOf(fsm.getSymbols()));

        // Symbol stays while it is used by other events
        fsm.remove(e1);
        Assertions.assertEquals(List.of(a), List.copyOf(fsm.getSymbols()));

        fsm.remove(e2);
        Assertions.assertEquals(List.of(a), List.copyOf(fsm.getSymbols()));

        // Symbol of the last event is removed with the event
        fsm.remove(e3);
        Assertions.assertTrue(fsm.getSymbols().isEmpty());

        // Event without symbol can be removed
        Event e4 = fsm.createEvent(s0, s1, null);
        fsm.remove(e4);
        Assertions.assertTrue(fsm.getEvents().isEmpty());
    }

    @Test
    void testReparentSymbols() {
        Fsm src = new Fsm();
        State s0 = src.createState("s0");
        State s1 = src.createState("s1");
        Event e0 = src.createEvent(s0, s1, src.createSymbol("a"));
        Event e1 = src.createEvent(s1, s0, null);

        Fsm dst = new Fsm();
        Symbol dstA = dst.createSymbol("a");
        dst.createState("x");
        dst.createState("y");
        Collection<MathNode> children = List.of(e0, e1);
        dst.reparentDependencies(src, children);
        Assertions.assertSame(dstA, e0.getSymbol());
        Assertions.assertNull(e1.getSymbol());

        // Name clash with a node that is not a symbol gets a derived symbol name
        Event e2 = src.createEvent(s0, s0, src.createSymbol("a1"));
        Fsm clash = new Fsm();
        clash.createState("a1");
        clash.reparentDependencies(src, List.of(e2));
        Assertions.assertNotNull(e2.getSymbol());
        Assertions.assertNotEquals("a1", clash.getNodeReference(e2.getSymbol()));
        Assertions.assertEquals(1, clash.getSymbols().size());

        // Missing symbol is created
        Fsm empty = new Fsm();
        Event e3 = src.createEvent(s1, s1, src.createSymbol("z"));
        empty.reparentDependencies(src, List.of(e3));
        Assertions.assertEquals("z", empty.getNodeReference(e3.getSymbol()));
    }

    @Test
    void testVisualFsm() {
        VisualFsm fsm = new VisualFsm(new Fsm());
        VisualState s0 = FsmTestUtils.createState(fsm, "s0", 0, 0);
        VisualState s1 = FsmTestUtils.createState(fsm, "s1", 2, 0);
        // The first created state is initial
        Assertions.assertTrue(s0.getReferencedComponent().isInitial());
        Assertions.assertFalse(s1.getReferencedComponent().isInitial());

        VisualEvent event = FsmTestUtils.connect(fsm, s0, s1, null);
        Assertions.assertNull(event.getReferencedConnection().getSymbol());
        Assertions.assertEquals("s0", fsm.getStateName(s0));
        Assertions.assertEquals(2, fsm.getVisualStates().size());
        Assertions.assertEquals(1, fsm.getVisualEvents().size());

        VisualEvent labelled = FsmTestUtils.connect(fsm, s1, s0, "a");
        Symbol a = labelled.getReferencedConnection().getSymbol();
        // Known bug: NullPointerException on an event without symbol
        Assertions.assertThrows(NullPointerException.class, () -> fsm.getVisualEvents(a));

        VisualFsm cycle = FsmTestUtils.createCycle();
        Symbol b = (Symbol) cycle.getMathModel().getNodeByReference("b");
        Assertions.assertEquals(1, cycle.getVisualEvents(b).size());
    }

    @Test
    void testEventSymbolProperty() {
        Fsm fsm = new Fsm();
        State s0 = fsm.createState("s0");
        State s1 = fsm.createState("s1");
        Event event = fsm.createEvent(s0, s1, null);
        PropertyDescriptor<?> property = FsmPropertyHelper.getEventSymbolProperty(fsm, event);

        Assertions.assertEquals("", property.getValue());

        setValue(property, "a");
        Assertions.assertNotNull(event.getSymbol());
        Assertions.assertEquals("a", property.getValue());
        Assertions.assertEquals(1, fsm.getSymbols().size());

        // Existing symbol is reused
        Event other = fsm.createEvent(s1, s0, null);
        setValue(FsmPropertyHelper.getEventSymbolProperty(fsm, other), "a");
        Assertions.assertSame(event.getSymbol(), other.getSymbol());
        Assertions.assertEquals(1, fsm.getSymbols().size());

        setValue(property, "");
        Assertions.assertNull(event.getSymbol());
        Assertions.assertEquals("", property.getValue());
        Assertions.assertEquals(1, fsm.getSymbols().size());
    }

    @Test
    void testSymbolProperties() {
        VisualFsm fsm = FsmTestUtils.createCycle();
        Collection<PropertyDescriptor<?>> properties = FsmPropertyHelper.getSymbolProperties(fsm);
        Assertions.assertEquals(3, properties.size());

        PropertyDescriptor<?> propertyA = properties.iterator().next();
        Assertions.assertEquals("Symbol a", propertyA.getName());
        Assertions.assertEquals("a", ((TextAction) propertyA.getValue()).getText());

        // Rename to a new name
        setValue(propertyA, new TextAction("x"));
        Assertions.assertNotNull(fsm.getMathModel().getNodeByReference("x"));
        Assertions.assertNull(fsm.getMathModel().getNodeByReference("a"));

        // Rename to an existing symbol merges the symbols
        PropertyDescriptor<?> propertyB = FsmPropertyHelper.getSymbolProperties(fsm).stream()
                .filter(p -> p.getName().equals("Symbol b")).findFirst().orElseThrow();

        setValue(propertyB, new TextAction("x"));
        Assertions.assertEquals(2, fsm.getMathModel().getSymbols().size());
        Assertions.assertEquals(2, fsm.getMathModel().getEvents(
                (Symbol) fsm.getMathModel().getNodeByReference("x")).size());

        // Rename to a node that is not a symbol is rejected
        PropertyDescriptor<?> propertyC = FsmPropertyHelper.getSymbolProperties(fsm).stream()
                .filter(p -> p.getName().equals("Symbol c")).findFirst().orElseThrow();

        Assertions.assertThrows(FormatException.class, () -> setValue(propertyC, new TextAction("s0")));
    }

    @Test
    void testVisualFsmProperties() {
        VisualFsm fsm = FsmTestUtils.createCycle();
        int modelPropertyCount = fsm.getProperties(null).getDescriptors().size();
        Assertions.assertTrue(modelPropertyCount >= 4);

        VisualEvent event = fsm.getVisualEvents().iterator().next();
        PropertyDescriptor<?> symbolProperty = fsm.getProperties(event).getDescriptors().stream()
                .filter(p -> p.getName().equals(Event.PROPERTY_SYMBOL)).findFirst().orElseThrow();

        Assertions.assertNotNull(symbolProperty.getValue());
    }

}
