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

    // The hash depends on the platform line separator
    private static final String CRLF_HASH = "a5372a3b96625090f4c9269be0a325b5d502cd841154a16a491613fd7b4053bf";
    private static final String LF_HASH = "72ba96a2575edab96111dcd92422f0d3f582120afb1378ee837fde59cf1dc704";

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
        Assertions.assertEquals(expected, ModelHasher.getFileHash(getResourceFile("model_hash.stg.work")));
    }

}
