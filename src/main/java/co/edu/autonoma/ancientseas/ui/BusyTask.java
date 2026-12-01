package co.edu.autonoma.ancientseas.ui;

import java.awt.Window;
import java.util.concurrent.ExecutionException;
import javax.swing.BorderFactory;
import javax.swing.JDialog;
import javax.swing.SwingWorker;
import javax.swing.WindowConstants;

final class BusyTask {

    @FunctionalInterface
    interface Work<T, E extends Exception> {

        T run() throws E;
    }

    private BusyTask() {
    }

    static <T, E extends Exception> T run(Window owner, String title, String message, Class<E> failureType,
            Work<T, E> work) throws E {
        JDialog dialog = new JDialog(owner, title, java.awt.Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        javax.swing.JLabel label = UiFactory.label(message, Theme.BODY, Theme.INK);
        label.setBorder(BorderFactory.createEmptyBorder(18, 28, 18, 28));
        dialog.add(label);
        dialog.pack();
        dialog.setLocationRelativeTo(owner);
        SwingWorker<T, Void> worker = new SwingWorker<>() {
            @Override
            protected T doInBackground() throws Exception {
                return work.run();
            }

            @Override
            protected void done() {
                dialog.dispose();
            }
        };
        worker.execute();
        if (!worker.isDone()) {
            dialog.setVisible(true);
        }
        try {
            return worker.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for " + title, e);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            if (cause instanceof Error error) {
                throw error;
            }
            throw failureType.cast(cause);
        }
    }
}
