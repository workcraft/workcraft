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

    // The hash depends on the platform line separator
    private static final String CRLF_HASH = "836c7c9f08e96ab7178f19ed4298738cf702f437cb74d6ddd31fa8db95ddc825";
    private static final String LF_HASH = "d3dabea3b66385d2e24c3fe6c21bb7ba30bf2d3af6d48f4140a5d3e0ced847ae";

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
        String expected = "\n".equals(System.lineSeparator()) ? LF_HASH : CRLF_HASH;
        Assertions.assertEquals(expected, ModelHasher.getFileHash(getResourceFile("model_hash.circuit.work")));
    }

}
