package org.workcraft.tasks;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

class TaskProgressTests {

    private final List<Double> updates = new ArrayList<>();
    private boolean isCancelRequested;

    @Test
    void stepsAreReportedAsFractionOfTotal() {
        TaskProgress progress = new TaskProgress(createMonitor());
        progress.setTotal(2);
        progress.step();
        progress.step();
        Assertions.assertEquals(List.of(0.0, 0.5), updates);
    }

    @Test
    void stepsWithoutTotalAreNotReported() {
        new TaskProgress(createMonitor()).step();
        Assertions.assertEquals(List.of(), updates);
    }

    @Test
    void requestedCancellationStopsStep() {
        TaskProgress progress = new TaskProgress(createMonitor());
        progress.setTotal(1);
        isCancelRequested = true;
        Assertions.assertThrows(TaskCancelledException.class, progress::step);
        Assertions.assertEquals(List.of(), updates);
    }

    private ProgressMonitor<Void> createMonitor() {
        return new BasicProgressMonitor<>() {
            @Override
            public boolean isCancelRequested() {
                return isCancelRequested;
            }

            @Override
            public void progressUpdate(double completion) {
                updates.add(completion);
            }
        };
    }

}
