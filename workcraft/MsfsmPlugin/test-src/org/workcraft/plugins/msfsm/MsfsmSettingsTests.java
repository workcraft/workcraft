package org.workcraft.plugins.msfsm;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.workcraft.Config;
import org.workcraft.Framework;

class MsfsmSettingsTests {

    @BeforeAll
    static void init() {
        final Framework framework = Framework.getInstance();
        framework.init();
        framework.resetConfig();
    }

    @Test
    void msfsmSettingsTest() {
        final Framework framework = Framework.getInstance();
        String prefix = "Tools.msfsm";

        Assertions.assertEquals(Config.toString(MsfsmSettings.getShowInMenu()),
                framework.getConfigVar(prefix + ".showInMenu", false));

        Assertions.assertEquals(Config.toString(MsfsmSettings.getCommand()),
                framework.getConfigVar(prefix + ".command", false));

        Assertions.assertEquals(Config.toString(MsfsmSettings.getArgs()),
                framework.getConfigVar(prefix + ".args", false));

        Assertions.assertEquals(Config.toString(MsfsmSettings.getAdvancedMode()),
                framework.getConfigVar(prefix + ".advancedMode", false));

        Assertions.assertEquals(Config.toString(MsfsmSettings.getPrintStdout()),
                framework.getConfigVar(prefix + ".printStdout", false));

        Assertions.assertEquals(Config.toString(MsfsmSettings.getPrintStderr()),
                framework.getConfigVar(prefix + ".printStderr", false));
    }

}
