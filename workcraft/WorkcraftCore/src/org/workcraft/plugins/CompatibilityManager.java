package org.workcraft.plugins;

import org.workcraft.Info;
import org.workcraft.Version;
import org.workcraft.exceptions.DeserialisationException;
import org.workcraft.exceptions.OperationCancelledException;
import org.workcraft.plugins.builtin.settings.DebugCommonSettings;
import org.workcraft.utils.DialogUtils;
import org.workcraft.utils.GuiUtils;
import org.workcraft.utils.LogUtils;
import org.workcraft.utils.WorkUtils;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

public class CompatibilityManager {

    /**
     * Answer to the question whether to load a file of a newer version, in the order of the dialog buttons.
     */
    public enum Answer { YES, YES_TO_ALL, NO }

    private static final class Replacement extends HashMap<String, String> {
    }

    private static final class ContextualReplacement extends HashMap<String, Replacement> {
    }

    private static final class NestedContextualReplacement extends HashMap<String, ContextualReplacement> {
    }

    private static final class ReplacementData {
        private final Replacement meta = new Replacement();
        private final Replacement model = new Replacement();
        private final ContextualReplacement global = new ContextualReplacement();
        private final NestedContextualReplacement local = new NestedContextualReplacement();
    }

    private static final class VersionedReplacementData extends TreeMap<Version, ReplacementData> {
    }

    private final VersionedReplacementData versionedReplacementData = new VersionedReplacementData();

    // Modification times of the files of newer versions that the user agreed to load
    private final Map<File, Long> acceptedFiles = new ConcurrentHashMap<>();

    // The user agreed to load all files of newer versions until Workcraft is closed
    private volatile boolean isAllAccepted;

    private BiFunction<String, String, Answer> confirmation = CompatibilityManager::showConfirmation;

    /**
     * Replaces the dialog (its message and question) that asks to load a file of a newer version; null restores it.
     */
    public void setConfirmation(BiFunction<String, String, Answer> value) {
        confirmation = (value != null) ? value : CompatibilityManager::showConfirmation;
    }

    private static Answer showConfirmation(String message, String question) {
        LogUtils.logWarning(message);
        // Files are also loaded by tasks, while the dialog belongs to the event dispatch thread
        int choice = GuiUtils.callOnEdt(() -> DialogUtils.showYesAllNoWarning(message + question, "Open file"));
        return Answer.values()[choice];
    }

    private ReplacementData getReplacementData(Version version) {
        ReplacementData result = versionedReplacementData.get(version);
        if (result == null) {
            result = new ReplacementData();
            versionedReplacementData.put(version, result);
        }
        return result;
    }

    private List<ReplacementData> getOrderedApplicableData(Version version) {
        List<ReplacementData> result = new ArrayList<>();
        for (Version sinceVersion : versionedReplacementData.keySet()) {
            if ((version == null) || (version.compareTo(sinceVersion) < 0)) {
                ReplacementData data = getReplacementData(sinceVersion);
                result.add(data);
            }
        }
        return result;
    }

    public void registerMetaReplacement(Version version, String oldMetaData, String metaData) {
        ReplacementData replacementData = getReplacementData(version);
        replacementData.meta.put(oldMetaData, metaData);
    }

    public void registerModelReplacement(Version version, String oldModelName, String modelName) {
        ReplacementData replacementData = getReplacementData(version);
        replacementData.model.put(oldModelName, modelName);
    }

    public void registerGlobalReplacement(Version version, String modelName, String pattern,
            String replacement) {

        ReplacementData replacementData = getReplacementData(version);
        Replacement replacementMap = replacementData.global.get(modelName);
        if (replacementMap == null) {
            replacementMap = new Replacement();
            replacementData.global.put(modelName, replacementMap);
        }
        replacementMap.put(pattern, replacement);
    }

    public void registerContextualReplacement(Version version, String modelName, String className,
            String pattern, String replacement) {

        ReplacementData replacementData = getReplacementData(version);
        ContextualReplacement contextualMap = replacementData.local.get(modelName);
        if (contextualMap == null) {
            contextualMap = new ContextualReplacement();
            replacementData.local.put(modelName, contextualMap);
        }
        Replacement replacementMap = contextualMap.get(className);
        if (replacementMap == null) {
            replacementMap = new Replacement();
            contextualMap.put(className, replacementMap);
        }
        replacementMap.put(pattern, replacement);
    }

    private String replace(String line, Map.Entry<String, String> replacement, String message) {
        String newline = line.replaceAll(replacement.getKey(), replacement.getValue());
        if (DebugCommonSettings.getVerboseCompatibilityManager()
                && (message != null) && !line.equals(newline)) {
            LogUtils.logInfo("Compatibility management: " + message);
            LogUtils.logInfo("  old: " + line);
            LogUtils.logInfo("  new: " + newline);
        }
        return newline;
    }

    private String replaceMetaData(Version version, String line) {
        for (ReplacementData data : getOrderedApplicableData(version)) {
            for (Map.Entry<String, String> replacement : data.meta.entrySet()) {
                if (line.contains(replacement.getKey())) {
                    line = replace(line, replacement, "legacy meta data");
                }
            }
        }
        return line;
    }

    private String replaceModelName(Version version, String line) {
        for (ReplacementData data : getOrderedApplicableData(version)) {
            for (Map.Entry<String, String> replacement : data.model.entrySet()) {
                if (line.contains(replacement.getKey())) {
                    line = replace(line, replacement, "legacy model class");
                }
            }
        }
        return line;
    }

    private String replaceGlobalEntry(Version version, String modelName, String line) {
        for (ReplacementData data : getOrderedApplicableData(version)) {
            Replacement replacementMap = data.global.get(modelName);
            if (replacementMap != null) {
                for (Map.Entry<String, String> replacement : replacementMap.entrySet()) {
                    line = replace(line, replacement, "global replacement");
                }
            }
        }
        return line;
    }

    private String replaceContextualEntry(Version version, String modelName, String className, String line) {
        for (ReplacementData data : getOrderedApplicableData(version)) {
            HashMap<String, Replacement> contextualMap = data.local.get(modelName);
            if (contextualMap != null) {
                Replacement replacementMap = contextualMap.get(className);
                if (replacementMap != null) {
                    for (Map.Entry<String, String> replacement : replacementMap.entrySet()) {
                        line = replace(line, replacement, "contextual replacement for " + className);
                    }
                }
            }
        }
        return line;
    }

    private String replaceEntry(Version version, String modelName, String className, String line) {
        line = replaceGlobalEntry(version, modelName, line);
        line = replaceContextualEntry(version, modelName, className, line);
        return line;
    }

    public InputStream process(File file) throws DeserialisationException, OperationCancelledException {
        InputStream result = null;
        try (ZipFile zipFile = new ZipFile(file, StandardCharsets.UTF_8)) {
            Version compatibilityVersion = WorkUtils.extractCompatibilityVersion(zipFile);
            Version currentVersion = Info.getVersion();
            Version currentReleaseVersion = new Version(currentVersion.major, currentVersion.minor,
                    currentVersion.revision, Version.Status.RELEASE);

            if ((compatibilityVersion != null) && (currentReleaseVersion.compareTo(compatibilityVersion) < 0)) {
                confirmLoading(file, "Workcraft v" + currentVersion + " may incorrectly read a file " +
                        "that is declared to be backward-compatible to v" + compatibilityVersion);
            }
            try (FileInputStream fis = new FileInputStream(file)) {
                result = process(fis, compatibilityVersion);
            }
        } catch (IOException e) {
            throw new DeserialisationException(e);
        }
        return result;
    }

    private void confirmLoading(File file, String message) throws OperationCancelledException {
        Long time = file.lastModified();
        if (!time.equals(acceptedFiles.get(file.getAbsoluteFile()))) {
            if (isAllAccepted) {
                LogUtils.logWarning(message + ". Loading the file '" + file.getAbsolutePath() + "'");
            } else {
                String question = ".\nProceed with loading the file '" + file.getAbsolutePath() + "' anyway?";
                Answer answer = confirmation.apply(message, question);
                if (answer == Answer.NO) {
                    throw new OperationCancelledException();
                }
                // Otherwise left as is, as another task may have got "Yes to all" meanwhile
                if (answer == Answer.YES_TO_ALL) {
                    isAllAccepted = true;
                }
            }
            acceptedFiles.put(file.getAbsoluteFile(), time);
        }
    }

    public ByteArrayInputStream process(InputStream is, Version version) throws IOException {
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        ZipInputStream zis = new ZipInputStream(is, StandardCharsets.UTF_8);
        ZipOutputStream zos = new ZipOutputStream(result, StandardCharsets.UTF_8);
        ZipEntry zei = null;
        BufferedReader reader = new BufferedReader(new InputStreamReader(zis, StandardCharsets.UTF_8));
        while ((zei = zis.getNextEntry()) != null) {
            ZipEntry zeo = new ZipEntry(zei.getName());
            zos.putNextEntry(zeo);
            String modelName = null;
            String className = null;
            String line = null;
            while ((line = reader.readLine()) != null) {
                line += "\n";
                if (WorkUtils.isMetaEntry(zei)) {
                    zos.write(replaceMetaData(version, line).getBytes(StandardCharsets.UTF_8));
                } else if (modelName == null) {
                    String processedLine = replaceModelName(version, line);
                    zos.write(processedLine.getBytes(StandardCharsets.UTF_8));
                    modelName = WorkUtils.extractModelName(processedLine);
                } else {
                    String s = WorkUtils.extractClassName(line);
                    if (s != null) {
                        className = s;
                    }
                    zos.write(replaceEntry(version, modelName, className, line).getBytes(StandardCharsets.UTF_8));
                }
            }
            zis.closeEntry();
            zos.closeEntry();
        }
        zos.close();
        result.close();
        return new ByteArrayInputStream(result.toByteArray());
    }

}
