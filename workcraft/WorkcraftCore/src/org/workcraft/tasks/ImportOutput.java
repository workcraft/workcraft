package org.workcraft.tasks;

import org.workcraft.workspace.ModelEntry;

/**
 * Imported model and whether to open it in editor.
 */
public record ImportOutput(ModelEntry modelEntry, boolean toOpen) {
}
