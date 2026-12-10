package org.workcraft.workspace;

import org.workcraft.gui.workspace.Path;
import org.workcraft.types.LinkedTwoWayMap;
import org.workcraft.utils.FileUtils;
import org.workcraft.utils.LogUtils;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.Map.Entry;
import java.util.concurrent.CopyOnWriteArrayList;

public class Workspace {

    public static final String EXTERNAL_PATH = "!External";

    // Works are loaded, created and closed on task threads while the GUI reads them, so the mounts and the open
    // files are only used under this lock; listeners are called after releasing it, so they may call back
    private final Object lock = new Object();
    private final Map<Path<String>, File> mounts = new HashMap<>();
    // Directories linked by the user, as opposed to the temporary mounts of opened work files
    private final Set<Path<String>> permanentMounts = new HashSet<>();
    private final LinkedTwoWayMap<Path<String>, WorkspaceEntry> openFiles = new LinkedTwoWayMap<>();
    private final List<WorkspaceListener> workspaceListeners = new CopyOnWriteArrayList<>();

    // Root of the paths of new works, whose files do not exist until saved; nothing is written there, so the
    // directory is not created (a unique name keeps every such file missing)
    private final File baseDir = new File(System.getProperty("java.io.tmpdir"),
            "workcraft-workspace-" + UUID.randomUUID());

    public Workspace() {
        addMount(Path.empty(), baseDir, true);
    }

    public File getFile(Path<String> wsPath) {
        List<String> names = Path.getPath(wsPath);
        MountTree current;
        synchronized (lock) {
            // An exact mount, as of every opened work, is found without building the tree of all the mounts
            File mountedFile = mounts.get(wsPath);
            if (mountedFile != null) {
                return mountedFile;
            }
            current = new MountTree(baseDir, mounts, Path.empty());
        }
        for (String name : names) {
            current = current.getSubtree(name);
        }
        return current.mountTo;
    }

    public File getFile(WorkspaceEntry we) {
        if (we == null) {
            return null;
        }
        synchronized (lock) {
            Path<String> path = openFiles.getKey(we);
            // Not in the workspace: the file of a detached work, not the workspace directory (the empty path)
            return (path == null) ? we.getDetachedFile() : getFile(path);
        }
    }

    public Path<String> getPath(File file) {
        Path<String> bestPath = null;
        Path<String> bestRel = null;
        synchronized (lock) {
            for (Entry<Path<String>, File> e : mounts.entrySet()) {
                Path<String> relative = getRelative(e.getValue(), file);
                if ((relative != null) && ((bestRel == null)
                        || (Path.getPath(relative).size() < Path.getPath(bestRel).size()))) {

                    bestRel = relative;
                    bestPath = e.getKey();
                }
            }
        }
        return (bestPath == null) ? null : Path.combine(bestPath, bestRel);
    }

    private Path<String> getRelative(File ancestor, File descendant) {
        ancestor = ancestor.getAbsoluteFile();
        descendant = descendant.getAbsoluteFile();
        List<String> strings = new ArrayList<>();
        while (descendant != null) {
            if (descendant.equals(ancestor)) {
                Path<String> result = Path.empty();
                for (int i = 0; i < strings.size(); i++) {
                    String suffix = strings.get(strings.size() - 1 - i);
                    result = Path.append(result, suffix);
                }
                return result;
            }
            strings.add(descendant.getName());
            descendant = descendant.getParentFile();
        }
        return null;
    }

    public void addMount(Path<String> path, File file, boolean temporary) {
        synchronized (lock) {
            addMountLocked(path, file, temporary);
        }
        fireWorkspaceChanged();
    }

    private void addMountLocked(Path<String> path, File file, boolean temporary) {
        // Mounts may overlap: a file is mounted on its own inside a linked directory (see mountWorkFile), and a
        // directory may be linked inside or around another one; only linking the same directory twice is refused
        final Path<String> wsPath = temporary ? null : getMountPath(file);
        if (wsPath != null) {
            throw new RuntimeException("Path already in the workspace: " + wsPath);
        }
        mounts.put(path, file.getAbsoluteFile());
        if (!temporary) {
            permanentMounts.add(path);
        }
    }

    public void removeMount(Path<String> path) {
        synchronized (lock) {
            mounts.remove(path);
            permanentMounts.remove(path);
        }
    }

    public void fireWorkspaceChanged() {
        // TODO: categorise and route events
        for (WorkspaceListener listener : workspaceListeners) {
            listener.workspaceLoaded();
        }
    }

    /**
     * A free path for a work in the directory, suffixing the name if it is taken. The path is claimed only when a
     * mount or a work is added there, so callers that may race do both under the lock (see mountWorkFile).
     */
    public Path<String> createWorkPath(Path<String> dir, String desiredName) {
        if ((desiredName == null) || desiredName.isEmpty()) {
            desiredName = "Untitled";
        }
        // The unnumbered name counts as the first, so the second is "Untitled 2"
        int i = 2;
        int dotIndex = desiredName.lastIndexOf(".");
        String name;
        String ext;
        if (dotIndex == -1) {
            name = desiredName;
            ext = null;
        } else {
            name = desiredName.substring(0, dotIndex);
            ext = desiredName.substring(dotIndex + 1);
        }
        synchronized (lock) {
            Path<String> path = Path.append(dir, desiredName);
            while (!isFreePath(path)) {
                path = Path.append(dir, name + ' ' + i++ + (ext == null ? "" : '.' + ext));
            }
            return path;
        }
    }

    private boolean isFreePath(Path<String> path) {
        return !mounts.containsKey(path) && !openFiles.containsKey(path) && !getFile(path).exists();
    }

    public void addWork(Path<String> path, WorkspaceEntry we) {
        synchronized (lock) {
            openFiles.put(path, we);
        }
        fireEntryAdded(we);
    }

    /**
     * Attaches a detached work (see WorkspaceEntry.createDetached) under the path of its file, without an editor. From
     * then on the workspace is the only holder of its file.
     */
    public void attachWork(WorkspaceEntry we) {
        attachWork(we, mountWorkFile(we.getDetachedFile()));
    }

    /**
     * Attaches a detached work under the given (free) path, e.g. one without a file. From then on the workspace holds
     * its path.
     */
    public void attachWork(WorkspaceEntry we, Path<String> path) {
        attachWork(we, path, null);
    }

    /**
     * As attachWork with a path, showing the work as part of the parent work (e.g. temporary works derived from
     * it) for as long as both are loaded.
     */
    public void attachWork(WorkspaceEntry we, Path<String> path, WorkspaceEntry parent) {
        we.clearDetached();
        we.setParentWork(parent);
        addWork(path, we);
    }

    public void removeWork(WorkspaceEntry we) {
        synchronized (lock) {
            Path<String> path = openFiles.getKey(we);
            openFiles.removeValue(we);
            we.setParentWork(null);
            // A file opened from outside the workspace is mounted only while its work is loaded, as a leftover mount
            // would clutter the workspace and keep its name taken (so another file of that name would get a suffix)
            if (isTemporaryExternalMount(path)) {
                mounts.remove(path);
            }
        }
        fireEntryRemoved(we);
    }

    public List<Path<String>> getPermanentMountPaths() {
        synchronized (lock) {
            return new ArrayList<>(permanentMounts);
        }
    }

    /**
     * Removes a directory linked by the user. Loaded works do not depend on it, as their files are mounted on their
     * own (see mountWorkFile).
     */
    public void removePermanentMount(Path<String> path) {
        removeMount(path);
        fireWorkspaceChanged();
    }

    private boolean isTemporaryExternalMount(Path<String> path) {
        if ((path == null) || !Path.root(EXTERNAL_PATH).equals(path.getParent())) {
            return false;
        }
        return mounts.containsKey(path) && !permanentMounts.contains(path);
    }

    public List<WorkspaceEntry> getWorks() {
        synchronized (lock) {
            return new ArrayList<>(openFiles.values());
        }
    }

    /**
     * Trim undo/redo history of all works to the current depth setting. Not done by the setting itself, as the
     * settings dialog applies values while they are edited, so cancelling it would not bring back dropped steps.
     */
    public void trimHistories() {
        for (WorkspaceEntry we : getWorks()) {
            we.trimHistory();
        }
    }

    public void addListener(WorkspaceListener l) {
        workspaceListeners.add(l);
    }

    public void removeListener(WorkspaceListener l) {
        workspaceListeners.remove(l);
    }

    public void fireEntryAdded(WorkspaceEntry we) {
        for (WorkspaceListener listener : workspaceListeners) {
            listener.entryAdded(we);
        }
    }

    public void fireEntryRemoved(WorkspaceEntry we) {
        for (WorkspaceListener listener : workspaceListeners) {
            listener.entryRemoved(we);
        }
    }

    public void fireEntryChanged(WorkspaceEntry we) {
        for (WorkspaceListener listener : workspaceListeners) {
            listener.entryChanged(we);
        }
    }

    /**
     * Path of a work file: its own mount under the external directory, added unless the file is mounted already. This
     * holds also for files inside linked directories, so that works do not depend on the links.
     */
    public Path<String> mountWorkFile(File file) {
        Path<String> path;
        synchronized (lock) {
            path = getMountPath(file);
            if (path != null) {
                return path;
            }
            path = mountExternalFileLocked(file);
        }
        fireWorkspaceChanged();
        return path;
    }

    /**
     * Path of the mount of exactly this file or directory; null if it is only reachable through a mount of a
     * directory containing it, or not at all (see getPath).
     */
    public Path<String> getMountPath(File file) {
        File absoluteFile = file.getAbsoluteFile();
        synchronized (lock) {
            for (Entry<Path<String>, File> mount : mounts.entrySet()) {
                if (mount.getValue().equals(absoluteFile)) {
                    return mount.getKey();
                }
            }
        }
        return null;
    }

    public Path<String> tempMountExternalFile(File file) {
        Path<String> path;
        synchronized (lock) {
            path = mountExternalFileLocked(file);
        }
        fireWorkspaceChanged();
        return path;
    }

    // Finding a free path and mounting there in one go, so that two threads cannot take the same path
    private Path<String> mountExternalFileLocked(File file) {
        Path<String> path = createWorkPath(Path.root(EXTERNAL_PATH), file.getName());
        addMountLocked(path, file, true);
        return path;
    }

    private void moveEntryHelper(Path<String> from, Path<String> to) throws IOException {
        File fileFrom = getFile(from);
        File fileTo = getFile(to);
        if (fileFrom.exists()) {
            FileUtils.moveFile(fileFrom, fileTo);
        }
        moveEntryLocked(from, to);
        File mountFrom = mounts.get(from);
        if (mountFrom != null) {
            mounts.remove(from);
            mounts.put(to, mountFrom);
            if (permanentMounts.remove(from)) {
                permanentMounts.add(to);
            }
        }
    }

    public void moveEntry(Path<String> from, Path<String> to) throws IOException {
        synchronized (lock) {
            moveEntryLocked(from, to);
        }
        fireWorkspaceChanged();
    }

    private void moveEntryLocked(Path<String> from, Path<String> to) throws IOException {
        final WorkspaceEntry openFileTo = openFiles.getValue(to);
        if (openFileTo != null) {
            final File toDelete = getFile(openFileTo);
            if (toDelete.exists() && !toDelete.delete()) {
                throw new IOException("Unable to delete '" + toDelete.getAbsolutePath() + "'");
            }
            final Path<String> newName = createWorkPath(to.getParent(), to.getNode());
            moveEntryHelper(to, newName);
        }
        String msg = "Work moved from " + from + " to " + to;
        final WorkspaceEntry openFileFrom = openFiles.getValue(from);
        if (openFileFrom == null) {
            msg += ".";
        } else {
            msg += " and the open file path is corrected.";
            openFiles.removeKey(from);
            openFiles.put(to, openFileFrom);
            // As on closing the work, the mount of a file opened from outside the workspace is not left behind
            if (isTemporaryExternalMount(from)) {
                mounts.remove(from);
            }
        }
        LogUtils.logInfo(msg);
    }

    public WorkspaceEntry getWork(File file) {
        synchronized (lock) {
            return getWork(getPath(file));
        }
    }

    public WorkspaceEntry getWork(Path<String> path) {
        synchronized (lock) {
            return openFiles.getValue(path);
        }
    }

    public Path<String> getPath(WorkspaceEntry entry) {
        synchronized (lock) {
            return openFiles.getKey(entry);
        }
    }

}
