package org.workcraft.gui.properties;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.workcraft.exceptions.ArgumentException;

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

    @Test
    void testInvalidCharacter() {
        StringProperty property = new StringProperty();
        String text = "a" + Character.toString(0x0007);
        Assertions.assertThrows(ArgumentException.class, () -> property.fromCellEditorValue(text));
        Assertions.assertFalse(property.isValidBeginning(text));
    }

}
