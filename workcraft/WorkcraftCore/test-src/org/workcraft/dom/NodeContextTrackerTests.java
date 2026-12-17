package org.workcraft.dom;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.workcraft.dom.math.MathConnection;
import org.workcraft.dom.math.MathGroup;
import org.workcraft.dom.math.MathNode;
import org.workcraft.observation.HierarchyEvent;
import org.workcraft.observation.HierarchySupervisor;
import org.workcraft.observation.NodesAddedEvent;
import org.workcraft.observation.NodesDeletedEvent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

class NodeContextTrackerTests {

    static class MockNode extends MathNode {

    }

    // Records the preset of the second node of every added or deleted connection, as the tracker sees it then
    private static class PresetRecorder extends HierarchySupervisor {

        private final NodeContextTracker<MockNode, MathConnection> tracker;
        private final List<Set<MockNode>> presets = new ArrayList<>();

        PresetRecorder(NodeContextTracker<MockNode, MathConnection> tracker) {
            this.tracker = tracker;
        }

        @Override
        public void handleEvent(HierarchyEvent e) {
            if (!(e instanceof NodesAddedEvent) && !(e instanceof NodesDeletedEvent)) {
                return;
            }
            for (Node node : e.getAffectedNodes()) {
                if (node instanceof MathConnection connection) {
                    presets.add(new HashSet<>(tracker.getPreset((MockNode) connection.getSecond())));
                }
            }
        }

    }

    private static List<PresetRecorder> attachRecorders(MathGroup group,
            NodeContextTracker<MockNode, MathConnection> tracker) {

        List<PresetRecorder> result = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            PresetRecorder recorder = new PresetRecorder(tracker);
            recorder.attach(group, false);
            result.add(recorder);
        }
        return result;
    }

    // Supervisors attached after the tracker see the changed connection, as the tracker is notified first
    @Test
    void testSupervisorsSeeChangedConnection() {
        MathGroup group = new MathGroup();
        MockNode n1 = new MockNode();
        MockNode n2 = new MockNode();
        group.add(n1);
        group.add(n2);
        NodeContextTracker<MockNode, MathConnection> tracker = new NodeContextTracker<>();
        tracker.attach(group);
        List<PresetRecorder> recorders = attachRecorders(group, tracker);
        MathConnection connection = new MathConnection(n1, n2);
        group.add(connection);
        group.remove(connection);

        for (PresetRecorder recorder : recorders) {
            Assertions.assertEquals(List.of(Set.of(n1), Set.of()), recorder.presets);
        }
    }

    // A container added later gets its observers in the order of its parent, so the tracker stays first
    @Test
    void testSupervisorsSeeConnectionInAddedContainer() {
        MathGroup group = new MathGroup();
        NodeContextTracker<MockNode, MathConnection> tracker = new NodeContextTracker<>();
        tracker.attach(group);
        List<PresetRecorder> recorders = attachRecorders(group, tracker);
        MathGroup subgroup = new MathGroup();
        MockNode n1 = new MockNode();
        MockNode n2 = new MockNode();
        subgroup.add(n1);
        subgroup.add(n2);
        group.add(subgroup);
        subgroup.add(new MathConnection(n1, n2));

        for (PresetRecorder recorder : recorders) {
            Assertions.assertEquals(List.of(Set.of(n1)), recorder.presets);
        }
    }

    @Test
    void testInit() {
        MathGroup group = new MathGroup();

        MockNode n1 = new MockNode();
        MockNode n2 = new MockNode();
        MockNode n3 = new MockNode();
        MockNode n4 = new MockNode();

        MathConnection con1 = new MathConnection(n1, n3);
        MathConnection con2 = new MathConnection(n2, n3);
        MathConnection con3 = new MathConnection(n3, n4);

        group.add(con1);
        group.add(con2);
        group.add(con3);

        group.add(n1);
        group.add(n2);
        group.add(n3);
        group.add(n4);

        NodeContextTracker<MockNode, MathConnection> nct = new NodeContextTracker<>();
        nct.attach(group);

        Set<MockNode> n4pre = nct.getPreset(n4);
        Assertions.assertEquals(1, n4pre.size());
        Assertions.assertTrue(n4pre.contains(n3));

        Set<MockNode> n3pre = nct.getPreset(n3);
        Assertions.assertEquals(2, n3pre.size());
        Assertions.assertTrue(n3pre.contains(n1));
        Assertions.assertTrue(n3pre.contains(n2));

        Set<MockNode> n3post = nct.getPostset(n3);
        Assertions.assertEquals(1, n3post.size());
        Assertions.assertTrue(n3post.contains(n4));

        Set<MockNode> n4post = nct.getPostset(n4);
        Assertions.assertTrue(n4post.isEmpty());

        Set<MockNode> n1pre = nct.getPreset(n1);
        Assertions.assertTrue(n1pre.isEmpty());
    }

    @Test
    void testAddRemove1() {
        MathGroup group = new MathGroup();

        NodeContextTracker<MockNode, MathConnection> nct = new NodeContextTracker<>();
        nct.attach(group);

        MockNode n1 = new MockNode();
        MockNode n2 = new MockNode();
        MockNode n3 = new MockNode();
        MockNode n4 = new MockNode();

        MathConnection con1 = new MathConnection(n1, n3);
        MathConnection con2 = new MathConnection(n2, n3);
        MathConnection con3 = new MathConnection(n3, n4);

        group.add(con1);
        group.add(con2);
        group.add(con3);

        group.add(n1);
        group.add(n2);
        group.add(n3);
        group.add(n4);

        Set<MockNode> n4pre = nct.getPreset(n4);
        Assertions.assertEquals(1, n4pre.size());
        Assertions.assertTrue(n4pre.contains(n3));

        Set<MockNode> n3pre = nct.getPreset(n3);
        Assertions.assertEquals(2, n3pre.size());
        Assertions.assertTrue(n3pre.contains(n1));
        Assertions.assertTrue(n3pre.contains(n2));

        Set<MockNode> n3post = nct.getPostset(n3);
        Assertions.assertEquals(1, n3post.size());
        Assertions.assertTrue(n3post.contains(n4));

        Set<MockNode> n4post = nct.getPostset(n4);
        Assertions.assertTrue(n4post.isEmpty());

        Set<MockNode> n1pre = nct.getPreset(n1);
        Assertions.assertTrue(n1pre.isEmpty());

        group.remove(n3);
        Assertions.assertTrue(nct.getPreset(n1).isEmpty());
        Assertions.assertTrue(nct.getPreset(n2).isEmpty());
        Assertions.assertTrue(nct.getPreset(n4).isEmpty());

        Assertions.assertTrue(nct.getPostset(n1).isEmpty());
        Assertions.assertTrue(nct.getPostset(n2).isEmpty());
        Assertions.assertTrue(nct.getPostset(n4).isEmpty());

        group.remove(con1);

        Assertions.assertTrue(nct.getPreset(n1).isEmpty());
        Assertions.assertTrue(nct.getPreset(n2).isEmpty());
        Assertions.assertTrue(nct.getPreset(n4).isEmpty());

        Assertions.assertTrue(nct.getPostset(n1).isEmpty());
        Assertions.assertTrue(nct.getPostset(n2).isEmpty());
        Assertions.assertTrue(nct.getPostset(n4).isEmpty());
    }

    @Test
    void testRemoveParallelConnection() {
        MathGroup group = new MathGroup();
        NodeContextTracker<MockNode, MathConnection> nct = new NodeContextTracker<>();
        nct.attach(group);
        MockNode n1 = new MockNode();
        MockNode n2 = new MockNode();
        group.add(n1);
        group.add(n2);
        MathConnection con1 = new MathConnection(n1, n2);
        MathConnection con2 = new MathConnection(n1, n2);
        group.add(con1);
        group.add(con2);

        // The remaining connection keeps the nodes linked
        group.remove(con1);
        Assertions.assertEquals(Set.of(con2), nct.getConnections(n1));
        Assertions.assertEquals(Set.of(n2), nct.getPostset(n1));
        Assertions.assertEquals(Set.of(n1), nct.getPreset(n2));

        group.remove(con2);
        Assertions.assertTrue(nct.getPostset(n1).isEmpty());
        Assertions.assertTrue(nct.getPreset(n2).isEmpty());

        // A connection removed after its first node
        MathConnection con3 = new MathConnection(n1, n2);
        group.add(con3);
        group.remove(n1);
        group.remove(con3);
        Assertions.assertTrue(nct.getPreset(n2).isEmpty());
        Assertions.assertTrue(nct.getConnections(n2).isEmpty());
    }

}
