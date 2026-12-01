package co.edu.autonoma.ancientseas.web;

/** The game worker's canvas in the browser; each call is implemented by the worker's JavaScript. */
public final class BrowserWorkerCanvas implements WorkerCanvas {

    private static native double nativePixelRatio();

    private static native boolean nativeFrameWanted();

    private static native void nativeCommitFrame(double[] commands, int length, String strings, double recordMs,
            double simSeconds, int status, String appliedSeqs);

    private static native void nativeUpload(int id, int[] argb, int width, int height);

    private static native void nativeRelease(int id);

    private static native void nativeReportScene(String json);

    @Override
    public double pixelRatio() {
        return nativePixelRatio();
    }

    @Override
    public boolean frameWanted() {
        return nativeFrameWanted();
    }

    @Override
    public void commitFrame(double[] commands, int length, String strings, double recordMs, double simSeconds,
            int status, String appliedSeqs) {
        nativeCommitFrame(commands, length, strings, recordMs, simSeconds, status, appliedSeqs);
    }

    @Override
    public void upload(int id, int[] argb, int width, int height) {
        nativeUpload(id, argb, width, height);
    }

    @Override
    public void release(int id) {
        nativeRelease(id);
    }

    @Override
    public void reportScene(String json) {
        nativeReportScene(json);
    }
}
