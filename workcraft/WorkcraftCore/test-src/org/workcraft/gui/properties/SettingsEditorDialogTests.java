package org.workcraft.gui.properties;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.workcraft.Config;
import org.workcraft.Framework;
import org.workcraft.plugins.builtin.settings.AbstractHiddenSettings;

import java.util.List;

class SettingsEditorDialogTests {

    private static final String DEFAULT_VALUE = "default";

    private static String shownValue = DEFAULT_VALUE;
    private static String hiddenValue = DEFAULT_VALUE;
    private static boolean isApplied;

    // Settings of a plugin, one of which is shown on the page of another plugin
    public static class OtherSettings extends AbstractHiddenSettings {
        @Override
        public List<PropertyDescriptor<?>> getDescriptors() {
            return List.of();
        }

        @Override
        public void load(Config config) {
            shownValue = config.getString("OtherSettings.shownValue", DEFAULT_VALUE);
            hiddenValue = config.getString("OtherSettings.hiddenValue", DEFAULT_VALUE);
        }

        @Override
        public void apply() {
            isApplied = true;
        }

        @Override
        public void save(Config config) {
            config.set("OtherSettings.shownValue", shownValue);
            config.set("OtherSettings.hiddenValue", hiddenValue);
        }
    }

    private static final class Page extends AbstractHiddenSettings {
        @Override
        public List<PropertyDescriptor<?>> getDescriptors() {
            return List.of(PropertyHelper.createSeparatorProperty("Title"),
                    new PropertyDeclaration<>(String.class, "Value",
                            value -> shownValue = value, () -> shownValue));
        }

        @Override
        public void load(Config config) {
        }

        @Override
        public void save(Config config) {
        }
    }

    @BeforeAll
    static void init() {
        Framework.getInstance().init();
        Framework.getInstance().getPluginManager().registerSettings(OtherSettings.class);
    }

    @BeforeEach
    void setValues() {
        shownValue = "changed";
        hiddenValue = "changed";
        isApplied = false;
    }

    @Test
    void previousValuesOfOtherSettingsAreRestored() {
        Config config = new Config();
        Framework.getInstance().getPluginManager().saveSettings(config);
        shownValue = "edited";
        SettingsEditorDialog.loadAllSettings(config);
        Assertions.assertEquals("changed", shownValue);
        Assertions.assertFalse(isApplied);
    }

    @Test
    void shownValueOfOtherSettingsIsReset() {
        SettingsEditorDialog.restoreDefaultValues(new Page());
        Assertions.assertEquals(DEFAULT_VALUE, shownValue);
    }

    @Test
    void valuesNotShownOnPageAreKept() {
        SettingsEditorDialog.restoreDefaultValues(new Page());
        Assertions.assertEquals("changed", hiddenValue);
    }

    @Test
    void unconfirmedValuesAreNotApplied() {
        SettingsEditorDialog.restoreDefaultValues(new Page());
        Assertions.assertFalse(isApplied);
    }

}
