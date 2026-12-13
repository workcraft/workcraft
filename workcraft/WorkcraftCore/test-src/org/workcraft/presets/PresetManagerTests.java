package org.workcraft.presets;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.workcraft.workspace.WorkspaceEntry;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

class PresetManagerTests {

    private static final String KEY = "presets";
    private static final String BELL = Character.toString(0x0007);

    private static PresetManager<String> createManager(WorkspaceEntry we) {
        PresetManager<String> manager = new PresetManager<>(we, KEY, new TextDataSerialiser(), null);
        manager.addExamplePreset("example", "E");
        return manager;
    }

    @Test
    void testSavePresets(@TempDir Path dir) throws IOException {
        File file = dir.resolve("linked.txt").toFile();
        Files.writeString(file.toPath(), "L");
        WorkspaceEntry we = new WorkspaceEntry();
        PresetManager<String> manager = createManager(we);
        Preset<String> plainPreset = manager.duplicatePreset(new Preset<>("plain", "P"));
        Preset<String> linkedPreset = new Preset<>("linked", "old");
        linkedPreset.setFile(file);
        manager.duplicatePreset(linkedPreset);
        Assertions.assertTrue(we.isChanged());

        List<Preset<String>> presets = createManager(we).getPresets();
        Assertions.assertEquals(3, presets.size());
        Assertions.assertEquals("linked", presets.get(0).getDescription());
        Assertions.assertEquals("L\n", presets.get(0).getData());
        Assertions.assertEquals(file.getAbsoluteFile(), presets.get(0).getFile());
        Assertions.assertEquals("plain", presets.get(1).getDescription());
        Assertions.assertEquals("P", presets.get(1).getData());
        Assertions.assertNull(presets.get(1).getFile());
        Assertions.assertEquals("example", presets.get(2).getDescription());

        manager.deletePreset(plainPreset);
        manager.deletePreset(linkedPreset);
        Assertions.assertNull(we.getResource(KEY));
        Assertions.assertEquals(1, createManager(we).getPresets().size());
    }

    @Test
    void testSavePresetsInvalidCharacter() {
        WorkspaceEntry we = new WorkspaceEntry();
        PresetManager<String> manager = createManager(we);
        manager.duplicatePreset(new Preset<>("plain", "P"));
        we.setChanged(false);
        manager.duplicatePreset(new Preset<>("invalid", "x" + BELL + "y"));
        Assertions.assertTrue(we.isChanged());
        List<Preset<String>> presets = createManager(we).getPresets();
        Assertions.assertEquals(3, presets.size());
        Assertions.assertEquals("invalid", presets.get(0).getDescription());
        Assertions.assertEquals("xy", presets.get(0).getData());
        Assertions.assertEquals("plain", presets.get(1).getDescription());
    }

    @Test
    void testSavePresetsInvalidCharacterInDescription() {
        WorkspaceEntry we = new WorkspaceEntry();
        PresetManager<String> manager = createManager(we);
        manager.duplicatePreset(new Preset<>("plain", "P"));
        we.setChanged(false);
        manager.duplicatePreset(new Preset<>("a" + BELL + "b", "D"));
        Assertions.assertTrue(we.isChanged());
        List<Preset<String>> presets = createManager(we).getPresets();
        Assertions.assertEquals(3, presets.size());
        Assertions.assertEquals("ab", presets.get(0).getDescription());
        Assertions.assertEquals("D", presets.get(0).getData());
    }

}
