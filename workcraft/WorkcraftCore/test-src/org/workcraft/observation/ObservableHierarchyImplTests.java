package org.workcraft.observation;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.workcraft.dom.math.MathGroup;

import java.util.ArrayList;
import java.util.List;

class ObservableHierarchyImplTests {

    @Test
    void testNotifiedInAttachOrder() {
        ObservableHierarchyImpl hierarchy = new ObservableHierarchyImpl();
        List<Integer> notified = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            int index = i;
            hierarchy.addObserver(e -> notified.add(index));
        }
        hierarchy.sendNotification(new NodesAddedEvent(null, new MathGroup()));

        Assertions.assertEquals(List.of(0, 1, 2, 3, 4, 5, 6, 7), notified);
    }

}
