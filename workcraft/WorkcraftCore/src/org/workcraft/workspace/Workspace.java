package org.workcraft.workspace;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.workcraft.exceptions.DeserialisationException;
import org.workcraft.gui.workspace.Path;
import org.workcraft.types.LinkedTwoWayMap;
import org.workcraft.utils.FileUtils;
import org.workcraft.utils.LogUtils;
import org.workcraft.utils.XmlUtils;
import org.xml.sax.SAXException;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.Map.Entry;

public class Workspace {

    public static final String EXTERNAL_PATH = "!External";

    private boolean temporary = true;
    private boolean changed = false;
    private File workspaceFile;
    private final Map<Path<String>, File> mounts = new HashMap<>();
    private final Map<Path<String>, File> permanentMounts = new HashMap<>();
    private final LinkedTwoWayMap<Path<String>, WorkspaceEntry> openFiles = new LinkedTwoWayMap<>();
    private final List<WorkspaceListener> workspaceListeners = new ArrayList<>();
    private final WorkspaceTree workspaceTree;

    public Workspace() {
        try {
            // Create temporary file, then remove it and create directory with the same name
            File baseDir = File.createTempFile("workspace", "");
            if (!baseDir.delete() || !baseDir.mkdir()) {
                throw new RuntimeException("Cannot create temporary workspace directory " + baseDir.getAbsolutePath());
            }
            workspaceFile = new File(baseDir, "workspace.works");
            baseDir.deleteOnExit();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        addMount(Path.empty(), getBaseDir(), true);
        workspaceTree = new WorkspaceTree(this);
    }

    public WorkspaceTree getTree() {
        return workspaceTree;
    }

    private File getBaseDir() {
        return workspaceFile.getParentFile();
    }

    public File getFile(Path<String> wsPath) {
        List<String> names = Path.getPath(wsPath);
        MountTree current = getHardMountsRoot();
        for (String name : names) {
            current = current.getSubtree(name);
        }
        return current.mountTo;
    }

    public File getFile(WorkspaceEntry we) {
        Path<String> path = (we == null) ? null : getPath(we);
        if (path == null) {
            // Not in the workspace: the file of a detached work, not the workspace directory (the empty path)
            return (we == null) ? null : we.getDetachedFile();
        }
        return getFile(path);
    }

    public Path<String> getPath(File file) {
        Entry<Path<String>, File> bestMount = null;
        Path<String> bestRel = null;
        synchronized (mounts) {
            for (Entry<Path<String>, File> e : mounts.entrySet()) {
                Path<String> relative = getRelative(e.getValue(), file);
                if ((relative != null) && ((bestRel == null)
                        || (Path.getPath(relative).size() < Path.getPath(bestRel).size()))) {

                    bestRel = relative;
                    bestMount = e;
                }
            }
        }
        if (bestMount == null) {
            return null;
        }
        return Path.combine(bestMount.getKey(), bestRel);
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
        // Mounts may overlap: a file is mounted on its own inside a linked directory (see mountWorkFile), and a
        // directory may be linked inside or around another one; only linking the same directory twice is refused
        final Path<String> wsPath = temporary ? null : getMountPath(file);
        if (wsPath != null) {
            throw new RuntimeException("Path already in the workspace: " + wsPath);
        }
        synchronized (mounts) {
            mounts.put(path, file.getAbsoluteFile());
        }
        if (!temporary) {
            final Path<String> relative = getRelative(getBaseDir(), file);
            if (relative != null) {
                file = new File(relative.toString().replace("/", File.pathSeparator));
            }
            permanentMounts.put(path, file);
        }
        fireWorkspaceChanged();
    }

    public void removeMount(Path<String> path) {
        synchronized (mounts) {
            mounts.remove(path);
        }
        permanentMounts.remove(path);
    }

    public void fireWorkspaceChanged() {
        // TODO: categorise and route events
        for (WorkspaceListener listener : workspaceListeners) {
            listener.workspaceLoaded();
        }
    }

    public Path<String> createWorkPath(Path<String> dir, String desiredName) {
        if ((desiredName == null) || desiredName.isEmpty()) {
            desiredName = "Untitled";
        }
        int i = 1;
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
        Path<String> path = Path.append(dir, desiredName);
        while (!isFreePath(path)) {
            path = Path.append(dir, name + ' ' + i++ + (ext == null ? "" : '.' + ext));
        }
        return path;
    }

    private boolean isFreePath(Path<String> path) {
        synchronized (mounts) {
            return !mounts.containsKey(path) && !openFiles.containsKey(path) && !getFile(path).exists();
        }
    }

    public void addWork(Path<String> path, WorkspaceEntry we) {
        openFiles.put(path, we);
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
        Path<String> path = getPath(we);
        openFiles.removeValue(we);
        we.setParentWork(null);
        // A file opened from outside the workspace is mounted only while its work is loaded, as a leftover mount
        // would clutter the workspace and keep its name taken (so another file of that name would get a suffix)
        if (isTemporaryExternalMount(path)) {
            removeMount(path);
        }
        fireEntryRemoved(we);
    }

    public List<Path<String>> getPermanentMountPaths() {
        return new ArrayList<>(permanentMounts.keySet());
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
        synchronized (mounts) {
            return mounts.containsKey(path) && !permanentMounts.containsKey(path);
        }
    }

    public List<WorkspaceEntry> getWorks() {
        return new ArrayList<>(openFiles.values());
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

    public boolean isChanged() {
        return changed;
    }

    public void load(File workspaceFile) throws DeserialisationException {
        clear();
        this.workspaceFile = workspaceFile;
        try {
            Document doc = XmlUtils.loadDocument(workspaceFile);
            Element root = doc.getDocumentElement();

            if (!"workcraft-workspace".equals(root.getNodeName())) {
                throw new DeserialisationException("not a Workcraft workspace file");
            }
            List<Element> mounts = XmlUtils.getChildElements("mount", root);
            for (Element mountElement : mounts) {
                final String mountPoint = mountElement.getAttribute("mountPoint");
                final String filePath = mountElement.getAttribute("filePath");
                File file = new File(filePath);
                if (!file.isAbsolute()) {
                    file = new File(getBaseDir(), file.getPath());
                }
                addMount(Path.fromString(mountPoint), file, false);
            }
            addMount(Path.empty(), getBaseDir(), true);
            setTemporary(false);
        } catch (SAXException | IOException e) {
            throw new DeserialisationException(e);
        }
        fireWorkspaceChanged();
    }

    public void clear() {
        if (!openFiles.isEmpty()) {
            throw new RuntimeException("Current Workspace has some open files. Must close them before loading.");
        }
        synchronized (mounts) {
            mounts.clear();
        }
        permanentMounts.clear();
        fireWorkspaceChanged();
    }

    public void save() {
        writeWorkspaceFile(workspaceFile);
    }

    public void saveAs(File newFile) {
        File newBaseDir = newFile.getParentFile();
        if (!newBaseDir.exists()) {
            if (!newBaseDir.mkdirs()) {
                throw new RuntimeException("Cannot create directory " + newBaseDir.getAbsolutePath());
            }
        }
        if (!newBaseDir.isDirectory()) {
            throw new RuntimeException("Workspace must be saved to a directory, not a file.");
        }
        try {
            for (File file : FileUtils.getDirectoryFiles(getBaseDir())) {
                if (!file.getAbsoluteFile().equals(workspaceFile.getAbsoluteFile())) {
                    FileUtils.copyAll(file, newBaseDir);
                }
            }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        writeWorkspaceFile(newFile);
        setWorkspaceFile(newFile);
    }

    private void setWorkspaceFile(File file) {
        workspaceFile = file;
        Path<String> empty = Path.empty();
        synchronized (mounts) {
            mounts.remove(empty);
        }
        addMount(empty, getBaseDir(), temporary);
    }

    private void writeWorkspaceFile(File file) {
        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        Document doc;
        DocumentBuilder db;
        try {
            db = dbf.newDocumentBuilder();
            doc = db.newDocument();
        } catch (ParserConfigurationException e) {
            System.err.println(e.getMessage());
            return;
        }

        Element root = doc.createElement("workcraft-workspace");
        doc.appendChild(root);

        for (Entry<Path<String>, File> mountEntry : permanentMounts.entrySet()) {
            Element e = doc.createElement("mount");
            e.setAttribute("mountPoint", mountEntry.getKey().toString());
            e.setAttribute("filePath", mountEntry.getValue().getPath());
            root.appendChild(e);
        }

        try {
            XmlUtils.saveDocument(doc, file);
            changed = false;
            fireWorkspaceSaved();
            setTemporary(false);
        } catch (IOException e) {
            System.err.println(e.getMessage());
        }
    }

    public void fireWorkspaceSaved() {
        changed = false;
        for (WorkspaceListener listener : workspaceListeners) {
            listener.workspaceSaved();
        }
    }

    public void fireEntryAdded(WorkspaceEntry we) {
        changed = true;
        for (WorkspaceListener listener : workspaceListeners) {
            listener.entryAdded(we);
        }
    }

    public void fireEntryRemoved(WorkspaceEntry we) {
        changed = true;
        for (WorkspaceListener listener : workspaceListeners) {
            listener.entryRemoved(we);
        }
    }

    public void fireEntryChanged(WorkspaceEntry we) {
        changed = true;
        for (WorkspaceListener listener : workspaceListeners) {
            listener.entryChanged(we);
        }
    }

    public boolean isTemporary() {
        return temporary;
    }

    public void setTemporary(boolean temporary) {
        this.temporary = temporary;
    }

    private MountTree getHardMountsRoot() {
        synchronized (mounts) {
            return new MountTree(getBaseDir(), mounts, Path.empty());
        }
    }

    public MountTree getRoot() {
        Map<Path<String>, File> allMounts;
        synchronized (mounts) {
            allMounts = new HashMap<>(mounts);
        }
        for (WorkspaceEntry we : new HashSet<>(openFiles.values())) {
            final File file = getFile(we.getWorkspacePath());
            if (!file.exists()) {
                Path<String> key = openFiles.getKey(we);
                if (key != null) {
                    allMounts.put(key, file);
                }
            }
        }
        return new MountTree(getBaseDir(), allMounts, Path.empty());
    }

    /**
     * Path of a work file: its own mount under the external directory, added unless the file is mounted already. This
     * holds also for files inside linked directories, so that works do not depend on the links.
     */
    public Path<String> mountWorkFile(File file) {
        Path<String> path = getMountPath(file);
        return (path != null) ? path : tempMountExternalFile(file);
    }

    /**
     * Path of the mount of exactly this file or directory; null if it is only reachable through a mount of a
     * directory containing it, or not at all (see getPath).
     */
    public Path<String> getMountPath(File file) {
        File absoluteFile = file.getAbsoluteFile();
        synchronized (mounts) {
            for (Entry<Path<String>, File> mount : mounts.entrySet()) {
                if (mount.getValue().equals(absoluteFile)) {
                    return mount.getKey();
                }
            }
        }
        return null;
    }

    public Path<String> tempMountExternalFile(File file) {
        final Path<String> path = createWorkPath(Path.root(EXTERNAL_PATH), file.getName());
        addMount(path, file, true);
        return path;
    }

    private void moveEntryHelper(Path<String> from, Path<String> to) throws IOException {
        File fileFrom = getFile(from);
        File fileTo = getFile(to);
        if (fileFrom.exists()) {
            FileUtils.moveFile(fileFrom, fileTo);
        }
        moveEntry(from, to);
        synchronized (mounts) {
            File mountFrom = mounts.get(from);
            if (mountFrom != null) {
                mounts.remove(from);
                final File perm = permanentMounts.get(from);
                mounts.put(to, mountFrom);
                if (perm != null) {
                    permanentMounts.remove(from);
                    permanentMounts.put(to, perm);
                }
            }
        }
    }

    public void moveEntry(Path<String> from, Path<String> to) throws IOException {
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
                removeMount(from);
            }
        }
        LogUtils.logInfo(msg);
        fireWorkspaceChanged();
    }

    public MountTree getMountTree(Path<String> path) {
        MountTree result = getRoot();
        for (String s : Path.getPath(path)) {
            result = result.getSubtree(s);
        }
        return result;
    }

    public WorkspaceEntry getWork(File file) {
        return getWork(getPath(file));
    }

    public WorkspaceEntry getWork(Path<String> path) {
        return openFiles.getValue(path);
    }

    public File getWorkspaceFile() {
        return workspaceFile;
    }

    public Path<String> getPath(WorkspaceEntry entry) {
        return openFiles.getKey(entry);
    }

}
