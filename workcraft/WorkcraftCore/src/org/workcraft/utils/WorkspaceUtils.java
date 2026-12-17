package org.workcraft.utils;

import org.workcraft.Framework;
import org.workcraft.dom.Model;
import org.workcraft.exceptions.DeserialisationException;
import org.workcraft.gui.workspace.Path;
import org.workcraft.workspace.FileFilters;
import org.workcraft.workspace.ModelEntry;
import org.workcraft.workspace.Workspace;
import org.workcraft.workspace.WorkspaceEntry;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

public class WorkspaceUtils {

    private static final String NO_FILE_HINT = "<no file>";

    public static boolean isApplicable(WorkspaceEntry we, Class<? extends Model<?, ?>> cls) {
        if (we != null) {
            return isApplicable(we.getModelEntry(), cls);
        }
        return false;
    }

    public static boolean isApplicable(ModelEntry me, Class<?> cls) {
        if (me != null) {
            return me.isApplicable(cls);
        }
        return false;
    }

    public static boolean isApplicableExact(WorkspaceEntry we, Class<? extends Model<?, ?>> cls) {
        if (we != null) {
            return isApplicableExact(we.getModelEntry(), cls);
        }
        return false;
    }

    public static boolean isApplicableExact(ModelEntry me, Class<? extends Model<?, ?>> cls) {
        if (me != null) {
            return me.isApplicableExact(cls);
        }
        return false;
    }

    public static <T> T getAs(WorkspaceEntry we, Class<T> cls) {
        T result = null;
        if (we != null) {
            result = getAs(we.getModelEntry(), cls);
        }
        return result;
    }

    public static <T> T getAs(ModelEntry me, Class<T> cls) {
        T result = null;
        if (me != null) {
            result = me.getAs(cls);
        }
        return result;
    }

    /**
     * Name of the work for the user: the name of its file without the work extension, or the title of a work that is
     * not saved to a file. See getLabelQualifier for telling apart works of the same name.
     */
    public static String getLabelName(WorkspaceEntry we) {
        File file = getSavedFileOrNull(we);
        return (file == null) ? we.getTitle() : getLabelName(file);
    }

    /**
     * Plain text for tooltips of the work: the absolute path of its file, or a hint that it has no file.
     */
    public static String getFileHint(WorkspaceEntry we) {
        File file = Framework.getInstance().getWorkspace().getFile(we);
        return ((file != null) && file.isFile()) ? file.getAbsolutePath() : NO_FILE_HINT;
    }

    /**
     * The nearest directory of the work's file that tells it apart from the other loaded works whose files have the
     * same name, shown as a path before the name: e.g. "lib1", or "a/..." for "a/lib" if the nearest directories are
     * the same; null if no other work has that name.
     */
    public static String getLabelQualifier(WorkspaceEntry we) {
        Workspace workspace = Framework.getInstance().getWorkspace();
        File file = getSavedFileOrNull(workspace, we);
        if (file == null) {
            return null;
        }
        List<File> otherFiles = new ArrayList<>();
        for (WorkspaceEntry otherWe : workspace.getWorks()) {
            File otherFile = (otherWe == we) ? null : getSavedFileOrNull(workspace, otherWe);
            if (otherFile != null) {
                otherFiles.add(otherFile);
            }
        }
        return getLabelQualifier(file, otherFiles);
    }

    /**
     * Sorts the works as the Workspace panel lists them: by label name, then by label qualifier (see
     * getLabelQualifiers, which gives them for all works at once).
     */
    public static void sortByLabel(List<WorkspaceEntry> wes, Map<WorkspaceEntry, String> qualifiers) {
        Map<WorkspaceEntry, String> names = new HashMap<>();
        for (WorkspaceEntry we : wes) {
            names.put(we, getLabelName(we));
        }
        wes.sort(Comparator.comparing(names::get, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(we -> String.valueOf(qualifiers.get(we))));
    }

    /**
     * getLabelQualifier for all loaded works at once: each work's file is looked up once, rather than once for every
     * other work, so this suits views showing all the works.
     */
    public static Map<WorkspaceEntry, String> getLabelQualifiers() {
        Workspace workspace = Framework.getInstance().getWorkspace();
        Map<WorkspaceEntry, File> files = new HashMap<>();
        for (WorkspaceEntry we : workspace.getWorks()) {
            File file = getSavedFileOrNull(workspace, we);
            if (file != null) {
                files.put(we, file);
            }
        }
        // Only files of the same name are told apart, so each is compared with those only, not with all the files
        Map<String, List<File>> filesByName = new HashMap<>();
        for (File file : files.values()) {
            filesByName.computeIfAbsent(getLabelName(file), name -> new ArrayList<>()).add(file);
        }
        Map<WorkspaceEntry, String> result = new HashMap<>();
        for (Map.Entry<WorkspaceEntry, File> entry : files.entrySet()) {
            File file = entry.getValue();
            String qualifier = getLabelQualifier(file, filesByName.get(getLabelName(file)));
            if (qualifier != null) {
                result.put(entry.getKey(), qualifier);
            }
        }
        return result;
    }

    /**
     * As getLabelQualifier for a work, but telling the file (or directory) apart from the given ones.
     */
    public static String getLabelQualifier(File file, Collection<File> otherFiles) {
        String name = getLabelName(file);
        List<List<String>> otherDirNames = new ArrayList<>();
        for (File otherFile : otherFiles) {
            if (name.equals(getLabelName(otherFile)) && !file.equals(otherFile)) {
                otherDirNames.add(getDirNames(otherFile));
            }
        }
        if (otherDirNames.isEmpty()) {
            return null;
        }
        List<String> dirNames = getDirNames(file);
        for (int count = 1; count <= dirNames.size(); count++) {
            List<String> tail = dirNames.subList(0, count);
            int tailCount = count;
            boolean isDistinct = otherDirNames.stream().noneMatch(names -> (names.size() >= tailCount)
                    && names.subList(0, tailCount).equals(tail));

            if (isDistinct) {
                String dirName = dirNames.get(count - 1);
                if (count == 1) {
                    return dirName;
                }
                // Shared nearer directories are elided, unless another work has the same directory at that depth
                boolean isAmbiguous = otherDirNames.stream().anyMatch(names -> (names.size() >= tailCount)
                        && names.get(tailCount - 1).equals(dirName));

                return isAmbiguous ? String.join("/", reversed(tail)) : dirName + "/...";
            }
        }
        // Directories of the others extend this one, e.g. "/lib" and "/x/lib"
        return "/" + String.join("/", reversed(dirNames));
    }

    /**
     * Work file of the work, or null if it is not saved. Unlike Workspace.getFile, this is null for a new work, whose
     * file in the workspace directory does not exist.
     */
    public static File getSavedFileOrNull(WorkspaceEntry we) {
        return getSavedFileOrNull(Framework.getInstance().getWorkspace(), we);
    }

    private static File getSavedFileOrNull(Workspace workspace, WorkspaceEntry we) {
        File file = workspace.getFile(we);
        return ((file != null) && file.isFile() && FileFilters.isWorkFile(file)) ? file : null;
    }

    private static String getLabelName(File file) {
        String name = file.getName();
        return name.endsWith(FileFilters.DOCUMENT_EXTENSION)
                ? name.substring(0, name.length() - FileFilters.DOCUMENT_EXTENSION.length()) : name;
    }

    // Names of the directories containing the file, nearest first
    private static List<String> getDirNames(File file) {
        List<String> result = new ArrayList<>();
        File dir = file.getAbsoluteFile().getParentFile();
        while ((dir != null) && !dir.getName().isEmpty()) {
            result.add(dir.getName());
            dir = dir.getParentFile();
        }
        return result;
    }

    private static List<String> reversed(List<String> names) {
        List<String> result = new ArrayList<>(names);
        Collections.reverse(result);
        return result;
    }

    public static boolean closeFileIfOpen(File file) {
        Framework framework = Framework.getInstance();
        Workspace workspace = framework.getWorkspace();
        Path<String> path = workspace.getPath(file);
        WorkspaceEntry we = workspace.getWork(path);
        boolean isOpen = (we != null);
        if (isOpen) {
            framework.closeWork(we);
            workspace.removeMount(path);
        }
        return isOpen;
    }

    /**
     * Applies the reader to the work of the given file and returns its result. A work that is already loaded is used
     * as is (so unsaved edits are seen); otherwise the file is read into a detached work (see
     * Framework.loadDetachedWork), which is not added to the workspace. The reader must only read the work and must
     * not keep it. Exceptions of the reader pass through as they are.
     */
    public static <T> T readFromWork(File file, Function<WorkspaceEntry, T> reader) throws DeserialisationException {
        Framework framework = Framework.getInstance();
        WorkspaceEntry we = framework.getWorkspace().getWork(file);
        if (we == null) {
            we = framework.loadDetachedWork(file);
        }
        return reader.apply(we);
    }

}
