package org.workcraft.gui.properties;

import org.workcraft.exceptions.ArgumentException;
import org.workcraft.utils.XmlUtils;

public class StringProperty extends AbstractBasicProperty<String> {

    @Override
    public String fromCellEditorValue(String editorComponentValue) {
        // Such text could not be saved
        String error = XmlUtils.getTextError(editorComponentValue);
        if (error != null) {
            throw new ArgumentException(error);
        }
        return editorComponentValue;
    }

    @Override
    public String toCellRendererValue(String value) {
        return (value == null) ? "" : value;
    }

    @Override
    public boolean isValidBeginning(String text) {
        return XmlUtils.getTextError(text) == null;
    }

}
