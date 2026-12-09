package org.workcraft.plugins.circuit.commands;

import org.workcraft.Framework;
import org.workcraft.commands.AbstractVerificationCommand;
import org.workcraft.commands.ScriptableCommand;
import org.workcraft.commands.TimeConsumingCommand;
import org.workcraft.plugins.circuit.Circuit;
import org.workcraft.plugins.circuit.tasks.CheckTask;
import org.workcraft.plugins.circuit.utils.CircuitVerificationGoals;
import org.workcraft.plugins.circuit.utils.VerificationUtils;
import org.workcraft.plugins.mpsat_verification.tasks.VerificationChainResultHandlingMonitor;
import org.workcraft.plugins.mpsat_verification.utils.CachedVerificationUtils;
import org.workcraft.plugins.mpsat_verification.utils.MpsatUtils;
import org.workcraft.plugins.stg.Stg;
import org.workcraft.plugins.stg.utils.StgUtils;
import org.workcraft.tasks.Result;
import org.workcraft.tasks.TaskManager;
import org.workcraft.utils.DialogUtils;
import org.workcraft.utils.WorkspaceUtils;
import org.workcraft.verification.CachedVerification;
import org.workcraft.verification.VerificationGoal;
import org.workcraft.workspace.WorkspaceEntry;

import java.io.File;
import java.util.List;

public class CombinedVerificationCommand
        extends AbstractVerificationCommand
        implements ScriptableCommand<Boolean>, TimeConsumingCommand {

    public static final Section SECTION
            = new Section("Individual essential properties [MPSat]", Position.TOP, 10);

    @Override
    public String getDisplayName() {
        return "All essential properties (reuse unfolding) [MPSat]";
    }

    @Override
    public boolean isApplicableTo(WorkspaceEntry we) {
        return WorkspaceUtils.isApplicable(we, Circuit.class);
    }

    @Override
    public Position getPosition() {
        return Position.TOP;
    }

    @Override
    public int getPriority() {
        return 20;
    }

    @Override
    public void run(WorkspaceEntry we) {
        queueTask(we);
    }

    @Override
    public Boolean execute(WorkspaceEntry we) {
        VerificationChainResultHandlingMonitor monitor = queueTask(we, false, true);
        return monitor.waitForHandledResult();
    }

    private VerificationChainResultHandlingMonitor queueTask(WorkspaceEntry we) {
        return queueTask(we, true, true);
    }

    private VerificationChainResultHandlingMonitor queueTask(WorkspaceEntry we, boolean interactive,
            boolean reuseCachedResults) {

        VerificationChainResultHandlingMonitor monitor = new VerificationChainResultHandlingMonitor(we);
        monitor.setInteractive(interactive);
        if (!checkPrerequisites(we)) {
            monitor.isFinished(Result.cancel());
            return monitor;
        }

        // Adjust the set of checked properties depending on availability of environment STG
        boolean checkConformation = checkConformation();
        boolean checkDeadlock = checkDeadlock();
        boolean checkPersistency = checkPersistency();

        Circuit circuit = WorkspaceUtils.getAs(we, Circuit.class);
        File envFile = circuit.getEnvironmentFile();
        Stg envStg = StgUtils.loadOrImportStg(envFile);
        if (envStg != null) {
            boolean noDummies = envStg.getDummyTransitions().isEmpty();
            // Dummies do not matter if output persistency holds vacuously
            if (!noDummies && checkPersistency && !CircuitVerificationGoals.OUTPUT_PERSISTENCY.isVacuousFor(we)) {
                String message = "Output persistency can currently be checked only for environment STGs without dummies";
                if (!checkConformation && !checkDeadlock) {
                    DialogUtils.showError(message);
                    monitor.isFinished(Result.cancel());
                    return monitor;
                } else {
                    String question = ".\n\nProceed with verification of other properties?";
                    if (!DialogUtils.showConfirmWarning(message, question)) {
                        monitor.isFinished(Result.cancel());
                        return monitor;
                    }
                    checkPersistency = false;
                }
            }
        } else {
            String message = envFile == null ? ""
                    : "Cannot read an STG model from the file:\n" + envFile.getAbsolutePath() + "\n\n";

            if (checkConformation) {
                message += "\nThe circuit conformation cannot be checked without environment STG.";
                if (!checkDeadlock && !checkPersistency) {
                    DialogUtils.showError(message);
                } else {
                    String question = "\n\nProceed with verification of the other properties?";
                    boolean proceed = DialogUtils.showConfirmWarning(message, question);
                    checkDeadlock &= proceed;
                    checkPersistency &= proceed;
                }
                checkConformation = false;
            }
        }
        if (!checkConformation && !checkDeadlock && !checkPersistency) {
            monitor.isFinished(Result.cancel());
            return monitor;
        }

        // Goals that are verified in this run depend on the adjustments above
        List<VerificationGoal> goals = CircuitVerificationGoals.getGoals(
                checkConformation, checkPersistency, checkDeadlock, false);

        CachedVerification cachedVerification = CachedVerificationUtils.create(we, goals,
                CircuitVerificationGoals.getDependencies(we));

        if (CachedVerificationUtils.tryReuse(monitor, cachedVerification,
                reuseCachedResults, () -> queueTask(we, true, false))) {

            return monitor;
        }

        // Goals that hold vacuously are not checked, but are reported and cached together with the others
        List<VerificationGoal> vacuousGoals = goals.stream().filter(goal -> goal.isVacuousFor(we)).toList();
        checkConformation &= !vacuousGoals.contains(CircuitVerificationGoals.CONFORMATION);
        checkPersistency &= !vacuousGoals.contains(CircuitVerificationGoals.OUTPUT_PERSISTENCY);
        checkDeadlock &= !vacuousGoals.contains(CircuitVerificationGoals.DEADLOCK_FREENESS);

        TaskManager manager = Framework.getInstance().getTaskManager();
        CheckTask task = new CheckTask(we, checkConformation, checkPersistency, checkDeadlock, vacuousGoals);
        String description = MpsatUtils.getToolchainDescription(we.getTitle());
        manager.queue(task, description, monitor);
        return monitor;
    }

    private boolean checkPrerequisites(WorkspaceEntry we) {
        return isApplicableTo(we)
                && VerificationUtils.checkCircuitHasComponents(we)
                && VerificationUtils.checkBlackboxComponents(we)
                && VerificationUtils.checkInterfaceInitialState(we)
                && VerificationUtils.checkInterfaceConstrains(we, true);
    }

    public boolean checkConformation() {
        return true;
    }

    public boolean checkPersistency() {
        return true;
    }

    public boolean checkDeadlock() {
        return true;
    }

}
