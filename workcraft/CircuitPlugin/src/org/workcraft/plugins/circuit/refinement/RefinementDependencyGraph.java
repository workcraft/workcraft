package org.workcraft.plugins.circuit.refinement;

import org.workcraft.Framework;
import org.workcraft.exceptions.DeserialisationException;
import org.workcraft.plugins.circuit.Circuit;
import org.workcraft.plugins.circuit.FunctionComponent;
import org.workcraft.plugins.stg.Stg;
import org.workcraft.tasks.TaskProgress;
import org.workcraft.utils.*;
import org.workcraft.workspace.ModelEntry;
import org.workcraft.workspace.WorkspaceEntry;

import java.io.File;
import java.util.*;
import java.util.stream.Collectors;

public class RefinementDependencyGraph {

    private static final String COMPOSITE_LABEL_SEPARATOR = ":";

    record VertexData(Map<String, File> data, ModelEntry me) {
        VertexData() {
            this(Collections.emptyMap(), null);
        }
    }

    private final File topFile;
    private final Map<File, VertexData> vertexOrderedDataMap = new LinkedHashMap<>();

    public RefinementDependencyGraph(WorkspaceEntry we) {
        this(Framework.getInstance().getWorkspace().getFile(we));
    }

    public RefinementDependencyGraph(File topFile) {
        this(topFile, null);
    }

    // Top model is used as is (not cloned), so it must not be changed. If null, it is loaded from the file.
    public RefinementDependencyGraph(File topFile, ModelEntry topModel) {
        this(topFile, topModel, new TaskProgress());
    }

    // The number of files is not known in advance, hence the progress is only used to stop loading them
    public RefinementDependencyGraph(File topFile, ModelEntry topModel, TaskProgress progress) {
        this.topFile = topFile;
        Deque<File> stack = new ArrayDeque<>();
        try {
            ModelEntry topMe = (topModel != null) ? topModel : WorkUtils.loadModel(topFile);
            Map<String, File> topDependencyMap = extractInstanceDependencyMap(topMe);
            getReverseOrderedDependencies(topDependencyMap).forEach(stack::push);
            vertexOrderedDataMap.put(topFile, new VertexData(topDependencyMap, topMe));
        } catch (DeserialisationException e) {
            String filePath = FileUtils.getFullPath(topFile);
            LogUtils.logError("Cannot read top-level file '" + filePath + "':\n" + e.getMessage());
        }

        Set<File> visited = new HashSet<>();
        while (!stack.isEmpty()) {
            progress.checkCancelled();
            File file = stack.pop();
            if (visited.add(file)) {
                if (!FileUtils.isReadableFile(file)) {
                    vertexOrderedDataMap.put(file, new VertexData(Collections.emptyMap(), null));
                } else {
                    try {
                        ModelEntry me = WorkUtils.loadModel(file);
                        Map<String, File> dependencyMap = extractInstanceDependencyMap(me);
                        getReverseOrderedDependencies(dependencyMap).forEach(stack::push);
                        vertexOrderedDataMap.put(file, new VertexData(dependencyMap, me));
                    } catch (DeserialisationException e) {
                        String filePath = FileUtils.getFullPath(file);
                        LogUtils.logError("Cannot read model from file '" + filePath + "':\n" + e.getMessage());
                    }
                }
            }
        }
    }

    private static List<File> getReverseOrderedDependencies(Map<String, File> dependencyMap) {
        List<File> result = new ArrayList<>(dependencyMap.values().stream()
                .filter(Objects::nonNull)
                .toList());

        SortUtils.sortNatural(result, File::getPath);
        Collections.reverse(result);
        return result;
    }

    public File getTopFile() {
        return topFile;
    }

    public boolean isTopFile(File file) {
        return (file != null) && file.equals(topFile);
    }

    private Map<String, File> extractInstanceDependencyMap(ModelEntry me) {
        Map<String, File> result = new HashMap<>();
        if (WorkspaceUtils.isApplicable(me, Stg.class)) {
            Stg stg = WorkspaceUtils.getAs(me, Stg.class);
            File refinementFile = stg.getRefinementFile();
            if (refinementFile != null) {
                String label = createEmptyLabel();
                result.put(label, refinementFile);
            }
        }
        if (WorkspaceUtils.isApplicable(me, Circuit.class)) {
            Circuit circuit = WorkspaceUtils.getAs(me, Circuit.class);
            for (FunctionComponent component : circuit.getFunctionComponents()) {
                String label = createCompositeLabel(circuit, component);
                File refinementFile = component.getRefinementFile();
                result.put(label, refinementFile);
            }
        }
        return result;
    }

    public static String createEmptyLabel() {
        return "";
    }

    public static String createCompositeLabel(Circuit circuit, FunctionComponent component) {
        return circuit.getComponentReference(component) + COMPOSITE_LABEL_SEPARATOR + component.getModule();
    }

    public static boolean isCompositeLabel(String label) {
        return (label != null) && label.contains(COMPOSITE_LABEL_SEPARATOR);
    }

    public static String getCompositeLabelPrefix(String compositeLabel) {
        int i = compositeLabel.indexOf(COMPOSITE_LABEL_SEPARATOR);
        return i < 0 ? compositeLabel : compositeLabel.substring(0, i);
    }


    public Set<File> getVertices() {
        return vertexOrderedDataMap.keySet();
    }

    public Map<String, File> getInstanceDependencyMap(File file) {
        return vertexOrderedDataMap.getOrDefault(file, new VertexData()).data;
    }

    public Set<File> getDependencies(File file) {
        return getInstanceDependencyMap(file).values().stream()
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
    }

    public Map<File, Set<File>> getSimpleGraph() {
        Map<File, Set<File>> result = new HashMap<>();
        for (File file : getVertices()) {
            result.put(file, getDependencies(file));
        }
        return result;
    }

    public boolean isCircuit(File file) {
        return WorkspaceUtils.isApplicable(vertexOrderedDataMap.getOrDefault(file, new VertexData()).me, Circuit.class);
    }

    public boolean isStg(File file) {
        return WorkspaceUtils.isApplicable(vertexOrderedDataMap.getOrDefault(file, new VertexData()).me, Stg.class);
    }

    public Set<File> getCircuitFiles() {
        return getVertices().stream()
                .filter(this::isCircuit)
                .collect(Collectors.toSet());
    }

    public Set<File> getStgFiles() {
        return getVertices().stream()
                .filter(this::isStg)
                .collect(Collectors.toSet());
    }

    public Set<File> getInvalidFiles() {
        return getVertices().stream()
                .filter(file -> !isStg(file) && !isCircuit(file))
                .collect(Collectors.toSet());
    }

    public ModelEntry getModelEntry(File file) {
        return vertexOrderedDataMap.getOrDefault(file, new VertexData()).me;
    }

    public String getFileDescription(File file) {
        if (isTopFile(file)) {
            if (!file.exists()) {
                return "(top-level circuit not saved in a file)";
            } else {
                return FileUtils.getFullPath(file) + " (top-level circuit)";
            }
        }
        return FileUtils.getFullPath(file);
    }

}
