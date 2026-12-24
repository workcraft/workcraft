package org.workcraft.plugins.circuit;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.workcraft.plugins.circuit.routing.basic.Point;
import org.workcraft.plugins.circuit.routing.basic.PortDirection;
import org.workcraft.plugins.circuit.routing.basic.RouterConnection;
import org.workcraft.plugins.circuit.routing.basic.RouterPort;
import org.workcraft.plugins.circuit.routing.impl.Router;
import org.workcraft.plugins.circuit.routing.impl.RouterTask;

import java.util.concurrent.atomic.AtomicInteger;

class RouterTests {

    private static final int CONNECTION_COUNT = 3;

    private static RouterTask createRouterTask() {
        RouterTask result = new RouterTask();
        for (int i = 0; i < CONNECTION_COUNT; i++) {
            RouterPort source = new RouterPort(PortDirection.EAST, new Point(0, 5 * i), true);
            RouterPort destination = new RouterPort(PortDirection.WEST, new Point(20, 5 * i), true);
            result.addPort(source);
            result.addPort(destination);
            result.addConnection(new RouterConnection(source, destination));
        }
        return result;
    }

    // The connections are routed twice, so these cancel at the start and in the middle of either phase
    @ParameterizedTest
    @ValueSource(ints = {0, 1, CONNECTION_COUNT, CONNECTION_COUNT + 1})
    void cancelStopsBeforeNextConnectionTest(int routedCount) {
        AtomicInteger checkCount = new AtomicInteger();
        Router router = new Router();
        Assertions.assertFalse(router.routeConnections(createRouterTask(),
                () -> checkCount.incrementAndGet() > routedCount));

        Assertions.assertEquals(routedCount + 1, checkCount.get());
        Assertions.assertNull(router.getRoutingResult());
    }

    @Test
    void routeAllConnectionsTest() {
        Router router = new Router();
        Assertions.assertTrue(router.routeConnections(createRouterTask(), () -> false));
        Assertions.assertEquals(CONNECTION_COUNT, router.getRoutingResult().size());
    }

}
