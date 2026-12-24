package org.workcraft.plugins.shutters;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.workcraft.Config;
import org.workcraft.Framework;

class ShuttersSettingsTests {

    @BeforeAll
    static void init() {
        final Framework framework = Framework.getInstance();
        framework.init();
        framework.resetConfig();
    }

    @Test
    void shuttersSettingsTest() {
        final Framework framework = Framework.getInstance();
        String prefix = "ShuttersSettings";

        Assertions.assertEquals(Config.toString(ShuttersSettings.getShuttersCommand()),
                framework.getConfigVar(prefix + ".shuttersCommand", false));

        Assertions.assertEquals(Config.toString(ShuttersSettings.getLtscatFolder()),
                framework.getConfigVar(prefix + ".ltscatfolder", false));

        Assertions.assertEquals(Config.toString(ShuttersSettings.getForcePositiveMode()),
                framework.getConfigVar(prefix + ".forcePositiveMode", false));

        Assertions.assertEquals(Config.toString(ShuttersSettings.getEspressoCommand()),
                framework.getConfigVar(prefix + ".espressoCommand", false));

        Assertions.assertEquals(Config.toString(ShuttersSettings.getAbcCommand()),
                framework.getConfigVar(prefix + ".defaultAbcCommand", false));
    }

}
