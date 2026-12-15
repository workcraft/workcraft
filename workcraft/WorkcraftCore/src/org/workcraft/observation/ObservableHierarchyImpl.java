package org.workcraft.observation;

import java.util.LinkedHashSet;
import java.util.SequencedSet;

public class ObservableHierarchyImpl implements ObservableHierarchy {

    private final SequencedSet<HierarchyObserver> observers = new LinkedHashSet<>();

    @Override
    public void addObserver(HierarchyObserver obs) {
        observers.add(obs);
    }

    @Override
    public void removeObserver(HierarchyObserver obs) {
        observers.remove(obs);
    }

    @Override
    public void removeAllObservers() {
        observers.clear();
    }

    public void sendNotification(HierarchyEvent e) {
        for (HierarchyObserver obs : observers) {
            obs.notify(e);
        }
    }

}
