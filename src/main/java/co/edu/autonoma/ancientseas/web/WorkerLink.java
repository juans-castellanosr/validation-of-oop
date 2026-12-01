package co.edu.autonoma.ancientseas.web;

/** A two-way line channel between the page and the worker; each side has one. */
public interface WorkerLink {

    /**
     * Sends one line to the other side.
     *
     * @param line the message, without line breaks
     */
    void post(String line);

    /**
     * Takes the next line received from the other side, without waiting.
     *
     * @return the line, or {@code null} if none is waiting
     */
    String poll();
}
