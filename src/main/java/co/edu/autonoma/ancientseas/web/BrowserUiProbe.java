package co.edu.autonoma.ancientseas.web;

/** Lab test hook: hands the bounds of identifiable Swing components to the page's JavaScript. */
public final class BrowserUiProbe {

    private BrowserUiProbe() {
    }

    /**
     * Publishes the identifiable components currently showing.
     *
     * @param lines one line per component: window title, identifier, x, y, width and height, tab separated
     */
    public static native void publish(String lines);
}
