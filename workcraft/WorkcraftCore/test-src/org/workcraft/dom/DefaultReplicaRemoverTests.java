package org.workcraft.dom;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.workcraft.dom.math.CommentNode;
import org.workcraft.dom.visual.MockVisualModel;
import org.workcraft.dom.visual.VisualComponent;
import org.workcraft.dom.visual.VisualReplica;
import org.workcraft.dom.visual.connections.VisualConnection;

import java.util.List;

class DefaultReplicaRemoverTests {

    @Test
    void testReplicaRemovedWithLastConnection() {
        MockVisualModel model = new MockVisualModel();
        VisualComponent master = new VisualComponent(new CommentNode());
        VisualComponent first = new VisualComponent(new CommentNode());
        VisualComponent second = new VisualComponent(new CommentNode());
        VisualReplica replica = new VisualReplica();
        replica.setMaster(master);
        model.add(master);
        model.add(first);
        model.add(second);
        model.add(replica);
        VisualConnection firstConnection = new VisualConnection(null, replica, first);
        VisualConnection secondConnection = new VisualConnection(null, replica, second);
        VisualConnection plainConnection = new VisualConnection(null, first, second);
        model.add(firstConnection);
        model.add(secondConnection);
        model.add(plainConnection);

        model.getRoot().remove(plainConnection);
        Assertions.assertSame(model.getRoot(), replica.getParent());

        model.getRoot().remove(firstConnection);
        Assertions.assertSame(model.getRoot(), replica.getParent());
        Assertions.assertEquals(List.of(replica), List.copyOf(master.getReplicas()));

        model.getRoot().remove(secondConnection);
        Assertions.assertNull(replica.getParent());
        Assertions.assertTrue(master.getReplicas().isEmpty());
    }

    @Test
    void testReplicaRemovedWithAllConnectionsAtOnce() {
        MockVisualModel model = new MockVisualModel();
        VisualComponent master = new VisualComponent(new CommentNode());
        VisualComponent first = new VisualComponent(new CommentNode());
        VisualReplica replica = new VisualReplica();
        replica.setMaster(master);
        model.add(master);
        model.add(first);
        model.add(replica);
        VisualConnection inConnection = new VisualConnection(null, first, replica);
        VisualConnection outConnection = new VisualConnection(null, replica, first);
        model.add(inConnection);
        model.add(outConnection);

        model.getRoot().remove(List.of(inConnection, outConnection));
        Assertions.assertNull(replica.getParent());
        Assertions.assertTrue(master.getReplicas().isEmpty());
    }

}
