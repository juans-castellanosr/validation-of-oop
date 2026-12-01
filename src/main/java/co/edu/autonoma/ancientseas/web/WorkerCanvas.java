package co.edu.autonoma.ancientseas.web;

/**
 * The game worker's drawing surface and its measurement hooks: in the browser an {@code OffscreenCanvas} driven
 * by the worker's JavaScript ({@link BrowserWorkerCanvas}); in tests, any implementation.
 */
public interface WorkerCanvas {

    /**
     * Returns the display's device pixel ratio.
     *
     * @return the ratio
     */
    double pixelRatio();

    /**
     * Tells whether the canvas has drawn the previous frame and wants a new one.
     *
     * @return whether to record a frame now
     */
    boolean frameWanted();

    /**
     * Hands over a recorded frame.
     *
     * @param commands    the recorded drawing commands
     * @param length      how many entries are used
     * @param strings     the texts the frame draws, separated by U+0001
     * @param recordMs    how long recording took
     * @param simSeconds  the simulated time of the snapshot the frame shows, which identifies new game states
     * @param status      the ordinal of the game status the frame shows
     * @param appliedSeqs comma-separated sequence numbers of the commands this frame is the first to reflect
     */
    void commitFrame(double[] commands, int length, String strings, double recordMs, double simSeconds, int status,
            String appliedSeqs);

    /**
     * Uploads an image the frames refer to by id.
     *
     * @param id     the image id
     * @param argb   the pixels
     * @param width  the width
     * @param height the height
     */
    void upload(int id, int[] argb, int width, int height);

    /**
     * Drops an uploaded image the frames no longer use.
     *
     * @param id the image id
     */
    void release(int id);

    /**
     * Describes the scene being played, so measurements state what they measured.
     *
     * @param json world size, creature count and the settings that change the drawing load
     */
    void reportScene(String json);
}
