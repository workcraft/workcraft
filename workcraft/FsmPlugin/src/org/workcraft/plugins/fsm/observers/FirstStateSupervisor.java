package org.workcraft.plugins.fsm.observers;

import org.workcraft.observation.HierarchyEvent;
import org.workcraft.observation.HierarchySupervisor;
import org.workcraft.observation.NodesAddingEvent;
import org.workcraft.plugins.fsm.VisualState;
import org.workcraft.utils.Hierarchy;

import java.util.Collection;

public class FirstStateSupervisor extends HierarchySupervisor {

    @Override
    public void handleEvent(HierarchyEvent e) {
        // Make the first created state initial
        if (e instanceof NodesAddingEvent) {
            Collection<VisualState> existingStates = Hierarchy.getChildrenOfType(getRoot(), VisualState.class);
            if (existingStates.isEmpty()) {
                Collection<VisualState> newStates = Hierarchy.filterNodesByType(e.getAffectedNodes(), VisualState.class);
                // Pasted states may bring their own initial state
                boolean hasInitial = newStates.stream().anyMatch(s -> s.getReferencedComponent().isInitial());
                if (!newStates.isEmpty() && !hasInitial) {
                    VisualState state = newStates.iterator().next();
                    state.getReferencedComponent().setInitial(true);
                }
            }
        }
    }

}
