package co.edu.autonoma.ancientseas.web;

/**
 * The browser's implementation of {@link WorkerLink}: both the page and the worker load this class, and
 * each provides the two JavaScript natives, which pass lines with {@code postMessage}.
 */
public final class BrowserWorkerLink implements WorkerLink {

    private static native void postLine(String line);

    private static native String pollLine();

    @Override
    public void post(String line) {
        postLine(line);
    }

    @Override
    public String poll() {
        return pollLine();
    }
}
