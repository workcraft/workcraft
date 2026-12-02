package org.workcraft.interop;

import org.workcraft.dom.Model;
import org.workcraft.exceptions.SerialisationException;
import org.workcraft.utils.FileUtils;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.Deque;

public interface Exporter {

    Deque<File> files = new ArrayDeque<>();

    Format getFormat();
    boolean isCompatible(Model<?, ?> model);
    void serialise(Model<?, ?> model, OutputStream out) throws SerialisationException;

    default File getCurrentFile() {
        return files.isEmpty() ? null : files.peek();
    }

    default void exportToFile(Model<?, ?> model, File file) throws SerialisationException {
        if (!isCompatible(model)) {
            throw new SerialisationException("Cannot export " + model.getDisplayName()
                    + " as  " + getFormat().getDescription());
        }
        if (!FileUtils.checkFileWritability(file)) {
            throw new SerialisationException("Cannot write file '" + file.getPath() + "'");
        }
        files.push(file);
        try {
            // Serialise to memory first, to keep the existing file intact on failure, then write it in place
            // to keep its permissions and links
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            serialise(model, buffer);
            Files.write(file.toPath(), buffer.toByteArray());
        } catch (IOException e) {
            throw new SerialisationException(e);
        } finally {
            if (!files.isEmpty()) {
                files.pop();
            }
        }
    }

}
