package org.workcraft.tasks;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.workcraft.dom.Model;
import org.workcraft.dom.math.AbstractMathModel;
import org.workcraft.dom.math.MathGroup;
import org.workcraft.dom.math.MathModel;
import org.workcraft.exceptions.SerialisationException;
import org.workcraft.interop.Exporter;
import org.workcraft.interop.Format;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;

class ExportTaskTests {

    private final MathModel model = new AbstractMathModel(new MathGroup()) { };
    private boolean cancelRequested = false;

    private final ProgressMonitor<Object> monitor = new BasicProgressMonitor<>() {
        @Override
        public boolean isCancelRequested() {
            return cancelRequested;
        }
    };

    private interface Serialiser {
        void serialise(OutputStream out) throws IOException, SerialisationException;
    }

    private static Exporter createExporter(Serialiser serialiser) {
        return new Exporter() {
            @Override
            public Format getFormat() {
                return null;
            }

            @Override
            public boolean isCompatible(Model<?, ?> model) {
                return true;
            }

            @Override
            public void serialise(Model<?, ?> model, OutputStream out) throws SerialisationException {
                try {
                    serialiser.serialise(out);
                } catch (IOException e) {
                    throw new SerialisationException(e);
                }
            }
        };
    }

    private Result<?> export(Path file, boolean cancelAfterOutput, boolean cancellable) {
        Exporter exporter = createExporter(out -> {
            out.write("ne".getBytes(StandardCharsets.UTF_8));
            out.write('w');
            cancelRequested = cancelAfterOutput;
        });

        return new ExportTask(exporter, model, file.toFile(), cancellable).run(monitor);
    }

    @Test
    void cancelledExportWritesNoFileTest(@TempDir Path dir) {
        Path file = dir.resolve("data.txt");
        Assertions.assertTrue(export(file, true, true).isCancel());
        Assertions.assertFalse(Files.exists(file));
    }

    @Test
    void cancelledExportKeepsExistingFileTest(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("data.txt");
        Files.writeString(file, "old");
        Assertions.assertTrue(export(file, true, true).isCancel());
        Assertions.assertEquals("old", Files.readString(file));
    }

    @Test
    void cancelStopsSerialisationAtNextOutputTest(@TempDir Path dir) {
        Path file = dir.resolve("data.txt");
        AtomicBoolean finished = new AtomicBoolean(false);
        Exporter exporter = createExporter(out -> {
            // Print writer swallows checked exceptions
            PrintWriter writer = new PrintWriter(out, true);
            writer.println("first");
            cancelRequested = true;
            writer.println("second");
            finished.set(true);
        });

        Assertions.assertTrue(new ExportTask(exporter, model, file.toFile(), true).run(monitor).isCancel());
        Assertions.assertFalse(finished.get());
        Assertions.assertFalse(Files.exists(file));
    }

    @Test
    void wrappedCancellationIsCancelTest(@TempDir Path dir) {
        Path file = dir.resolve("data.txt");
        AtomicBoolean finished = new AtomicBoolean(false);
        Exporter exporter = createExporter(out -> {
            cancelRequested = true;
            try {
                out.write('a');
                finished.set(true);
            } catch (RuntimeException e) {
                throw new SerialisationException(e);
            }
        });

        Assertions.assertTrue(new ExportTask(exporter, model, file.toFile(), true).run(monitor).isCancel());
        Assertions.assertFalse(finished.get());
    }

    @Test
    void failedCancellableExportTest(@TempDir Path dir) {
        Path file = dir.resolve("data.txt");
        Exporter exporter = createExporter(out -> {
            throw new SerialisationException("Serialisation failure");
        });

        Assertions.assertTrue(new ExportTask(exporter, model, file.toFile(), true).run(monitor).isFailure());
    }

    @Test
    void finishedCancellableExportTest(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("data.txt");
        Assertions.assertTrue(export(file, false, true).isSuccess());
        Assertions.assertEquals("new", Files.readString(file));
    }

    @Test
    void nonCancellableExportIgnoresCancelTest(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("data.txt");
        Assertions.assertTrue(export(file, true, false).isSuccess());
        Assertions.assertEquals("new", Files.readString(file));
    }

}
