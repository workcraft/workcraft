package org.workcraft.plugins.stg;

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
 * fixture has all node types and properties of the STG math model, so any change of its serialisation shows here.
 */
class ModelHashTests {

    private static final String HASH = "4fcb7278ecd9cf4f36e9fc41d18aa6610f7506289fa998b6c7686074178e3525";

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
        Assertions.assertEquals(HASH, ModelHasher.getFileHash(getResourceFile("model_hash.stg.work")));
    }

}
