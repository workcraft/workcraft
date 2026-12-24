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
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

public interface Exporter {

    Deque<File> files = new ArrayDeque<>();

    Format getFormat();
    boolean isCompatible(Model<?, ?> model);
    void serialise(Model<?, ?> model, OutputStream out) throws SerialisationException;

    default File getCurrentFile() {
        return files.isEmpty() ? null : files.peek();
    }

    default void exportToFile(Model<?, ?> model, File file) throws SerialisationException {
        exportToFile(model, file, () -> false);
    }

    /**
     * Exports the model unless cancellation is requested before its data is written to the file. The request is
     * checked whenever the exporter outputs data, so an exporter that outputs it all at the end runs until then.
     *
     * @return false if the export was cancelled, so an existing file is kept intact
     */
    default boolean exportToFile(Model<?, ?> model, File file, BooleanSupplier cancelRequested)
            throws SerialisationException {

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
            ByteArrayOutputStream buffer = createCancellableBuffer(cancelRequested);
            serialise(model, buffer);
            if (cancelRequested.getAsBoolean()) {
                return false;
            }
            Files.write(file.toPath(), buffer.toByteArray());
            return true;
        } catch (CancellationException | SerialisationException e) {
            // Exporter may wrap the cancellation, e.g. Batik does for PNG
            if (cancelRequested.getAsBoolean()) {
                return false;
            }
            throw e;
        } catch (IOException e) {
            throw new SerialisationException(e);
        } finally {
            if (!files.isEmpty()) {
                files.pop();
            }
        }
    }

    private static ByteArrayOutputStream createCancellableBuffer(BooleanSupplier cancelRequested) {
        return new ByteArrayOutputStream() {
            @Override
            public void write(int b) {
                checkCancel();
                super.write(b);
            }

            @Override
            public void write(byte[] b, int off, int len) {
                checkCancel();
                super.write(b, off, len);
            }

            // Unchecked exception, as print writers and streams swallow IOException
            private void checkCancel() {
                if (cancelRequested.getAsBoolean()) {
                    throw new CancellationException();
                }
            }
        };
    }

}
