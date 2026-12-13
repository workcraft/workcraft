package org.workcraft.plugins.mpsat_verification;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.workcraft.Framework;
import org.workcraft.exceptions.DeserialisationException;
import org.workcraft.plugins.mpsat_verification.tasks.CombinedChainOutput;
import org.workcraft.plugins.mpsat_verification.tasks.CombinedChainTask;
import org.workcraft.plugins.mpsat_verification.tasks.VerificationChainOutput;
import org.workcraft.tasks.Result;
import org.workcraft.tasks.Task;
import org.workcraft.utils.PackageUtils;
import org.workcraft.workspace.WorkspaceEntry;

import java.net.URL;
import java.util.List;

class CombinedChainTaskTests {

    @BeforeAll
    static void init() {
        Framework.getInstance().init();
    }

    @Test
    void testCancelledExtraTask() throws DeserialisationException {
        Framework framework = Framework.getInstance();
        String workName = PackageUtils.getPackagePath(getClass(), "vme.stg.work");
        URL url = ClassLoader.getSystemClassLoader().getResource(workName);
        WorkspaceEntry we = framework.loadWork(url.getFile());
        Task<VerificationChainOutput> extraTask = monitor -> Result.cancel();
        CombinedChainTask task = new CombinedChainTask(we, List.of(), extraTask);

        Result<? extends CombinedChainOutput> result = framework.getTaskManager().execute(task, "Combined check");

        Assertions.assertTrue(result.isCancel());
        Assertions.assertNull(result.getCause());
        framework.closeWork(we);
    }

}
