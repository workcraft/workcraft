package org.workcraft.plugins.circuit;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.workcraft.Framework;
import org.workcraft.utils.ModelHasher;
import org.workcraft.utils.PackageUtils;

import java.io.File;
import java.net.URISyntaxException;
import java.net.URL;

/**
 * Cached verification results are stored with the model hash, so a change of the hash makes them all stale. The
 * fixture has all node types and properties of the circuit math model (pages, comments, joints, set and reset
 * functions, refinement, environment and each flag set), so any change of its serialisation shows here.
 */
class ModelHashTests {

    private static final String HASH = "b5403d5e460abbe991fc8988c4b002d7deced198d55f3a32bc5635d6c6e55925";

    @BeforeAll
    static void init() {
        Framework.getInstance().init();
    }

    private File getResourceFile(String name) throws URISyntaxException {
        URL url = ClassLoader.getSystemClassLoader().getResource(PackageUtils.getPackagePath(getClass(), name));
        return new File(url.toURI());
    }

    @Test
    void testModelHash() throws URISyntaxException {
        Assertions.assertEquals(HASH, ModelHasher.getFileHash(getResourceFile("model_hash.circuit.work")));
    }

}
