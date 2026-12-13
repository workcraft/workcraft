package org.workcraft.gui.properties;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class StringPropertyTests {

    @Test
    void testValue() {
        StringProperty property = new StringProperty();
        Assertions.assertEquals(" a|b ", property.fromCellEditorValue(" a|b "));
        Assertions.assertEquals("", property.fromCellEditorValue(""));
        Assertions.assertEquals("", property.toCellRendererValue(null));
        Assertions.assertEquals("a", property.toCellRendererValue("a"));
        Assertions.assertTrue(property.isValidBeginning("a"));
    }

}
