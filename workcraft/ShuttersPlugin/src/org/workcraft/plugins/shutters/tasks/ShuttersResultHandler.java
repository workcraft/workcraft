package org.workcraft.plugins.shutters.tasks;

import org.workcraft.Framework;
import org.workcraft.tasks.BasicProgressMonitor;
import org.workcraft.tasks.Result;

import javax.swing.*;

public class ShuttersResultHandler extends BasicProgressMonitor<ShuttersOutput>  {

    @Override
    public void isFinished(Result<? extends ShuttersOutput> result) {
        super.isFinished(result);
        if (result.isSuccess()) {
            System.out.println(result.getPayload().getStdout());
        } else if (result.isFailure()) {
            String errorMessage = result.getPayload().getError();
            Framework framework = Framework.getInstance();
            JOptionPane.showMessageDialog(framework.getMainWindow(), errorMessage, "Shutters error", JOptionPane.ERROR_MESSAGE);
        }
    }

}
