package org.workcraft.plugins.mpsat_verification.tasks;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.workcraft.dom.math.MathNode;
import org.workcraft.plugins.pcomp.CompositionData;
import org.workcraft.plugins.stg.SignalTransition;
import org.workcraft.plugins.stg.Stg;
import org.workcraft.plugins.stg.StgPlace;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

class CompositionTransformerTests {

    @Test
    void testShadowEnablerPlaceWithSignalShadow() {
        Stg stg = new Stg();
        SignalTransition transition = stg.createSignalTransition("shadow", SignalTransition.Direction.PLUS, null);
        checkShadowEnablerPlace(stg, transition);
    }

    @Test
    void testShadowEnablerPlaceWithDummyShadow() {
        Stg stg = new Stg();
        checkShadowEnablerPlace(stg, stg.createDummyTransition("shadow", null));
    }

    @Test
    void testShadowEnablerPlaceWithPlaceShadow() {
        Stg stg = new Stg();
        checkShadowEnablerPlace(stg, stg.createPlace("shadow", null));
    }

    private void checkShadowEnablerPlace(Stg stg, MathNode userNode) {
        String userRef = stg.getNodeReference(userNode);
        CompositionTransformer transformer = new CompositionTransformer(stg, getEmptyCompositionData());
        StgPlace shadowEnablerPlace = transformer.insertShadowEnablerPlace(null);
        Assertions.assertEquals(1, shadowEnablerPlace.getTokens());
        Assertions.assertEquals(userRef, stg.getNodeReference(userNode));
        Assertions.assertNotEquals(userRef, stg.getNodeReference(shadowEnablerPlace));
    }

    private CompositionData getEmptyCompositionData() {
        byte[] bytes = "<composition/>".getBytes(StandardCharsets.UTF_8);
        return new CompositionData(new ByteArrayInputStream(bytes));
    }

}
