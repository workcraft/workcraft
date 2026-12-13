package org.workcraft.plugins.builtin.serialisation.xml;

import org.w3c.dom.Element;
import org.workcraft.exceptions.SerialisationException;
import org.workcraft.serialisation.BasicXMLSerialiser;
import org.workcraft.utils.LogUtils;
import org.workcraft.utils.XmlUtils;

public class StringSerialiser implements BasicXMLSerialiser<String> {

    @Override
    public String getClassName() {
        return String.class.getName();
    }

    @Override
    public void serialise(Element element, String object) throws SerialisationException {
        String value = object;
        // Text set by a script or an import is not checked on input, and would otherwise make the model unsavable
        if (XmlUtils.getTextError(object) != null) {
            value = XmlUtils.removeInvalidCharacters(object);
            LogUtils.logWarning("Characters not allowed in XML are removed from text '" + value + "'");
        }
        element.setAttribute("value", value);
    }

}
