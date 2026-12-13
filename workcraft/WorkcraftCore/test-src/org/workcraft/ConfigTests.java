package org.workcraft;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.util.Set;

class ConfigTests {

    @Test
    void testSaveAndLoad(@TempDir File dir) {
        Config config = new Config();
        config.set("root", "r");
        config.set("rootNull", null);
        config.set("group.b", "2");
        config.set("group.a", "1");
        config.set("other.x", "x");
        File file = new File(dir, "config.xml");
        config.save(file);

        Config loaded = new Config();
        loaded.load(file);
        Assertions.assertEquals("r", loaded.get("root"));
        Assertions.assertNull(loaded.get("rootNull"));
        Assertions.assertEquals(Set.of("root"), loaded.getKeyNames(null));
        Assertions.assertEquals(Set.of("group", "other"), loaded.getGroupNames());
        Assertions.assertEquals("1", loaded.get("group.a"));
        Assertions.assertEquals("2", loaded.get("group.b"));
        Assertions.assertEquals("x", loaded.get("other.x"));
    }

    @Test
    void testSaveWithCharacterNotAllowedInXml(@TempDir File dir) {
        Config config = new Config();
        config.set("root", "r");
        config.set("group.bad", "a\u0007b");
        File file = new File(dir, "config.xml");
        config.save(file);

        Config loaded = new Config();
        loaded.load(file);
        Assertions.assertEquals("r", loaded.get("root"));
        Assertions.assertEquals("ab", loaded.get("group.bad"));
    }

}
