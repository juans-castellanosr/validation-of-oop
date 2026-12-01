package co.edu.autonoma.ancientseas.web;

/** Places the worker's canvas over the ocean component of the page; implemented by the page's JavaScript. */
public final class BrowserOceanCanvas {

    private BrowserOceanCanvas() {
    }

    /**
     * Shows the canvas over a component of a window, or hides it.
     *
     * @param windowTitle the title of the window that holds the component
     * @param x           the component's x inside the window
     * @param y           the component's y inside the window
     * @param width       the component's width
     * @param height      the component's height
     * @param visible     whether the canvas must be shown
     */
    public static native void place(String windowTitle, int x, int y, int width, int height, boolean visible);
}
