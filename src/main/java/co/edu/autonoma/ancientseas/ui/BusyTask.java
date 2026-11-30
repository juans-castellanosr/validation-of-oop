package co.edu.autonoma.ancientseas.ui;

import java.awt.Window;
import java.util.concurrent.ExecutionException;
import javax.swing.BorderFactory;
import javax.swing.JDialog;
import javax.swing.SwingWorker;
import javax.swing.WindowConstants;

/**
 * Runs a slow task on a worker thread while a small modal message tells the visitor to wait, so the window
 * keeps repainting and the calling code can still read top to bottom. Must be called on the event dispatch
 * thread.
 */
final class BusyTask {

    /**
     * A task that returns a value and may fail with one checked exception type.
     *
     * @param <T> the result type
     * @param <E> the checked exception it may throw
     */
    @FunctionalInterface
    interface Work<T, E extends Exception> {

        /**
         * Does the work, off the event dispatch thread.
         *
         * @return the result
         * @throws E if the work fails
         */
        T run() throws E;
    }

    private BusyTask() {
    }

    /**
     * Runs the work and waits for it while a modal message is shown over the owner.
     *
     * @param <T>         the result type
     * @param <E>         the checked exception the work may throw
     * @param owner       the window the message belongs to
     * @param title       the message window title
     * @param message     what is happening, for the visitor
     * @param failureType the checked exception type the work may throw, rethrown unchanged
     * @param work        the work to run
     * @return the work's result
     * @throws E if the work threw it
     */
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
