package unihub.service;

/**
 * Background thread that keeps the inbox up to date. Every few seconds it
 * asks UniHubService to check the sources whose interval has passed
 * (WhatsApp/Telegram every 30 seconds, Spectrum every 15 minutes).
 */
public final class SyncWorker extends Thread {

    private final UniHubService service;
    private final int tickSeconds;
    private volatile boolean running = true;

    /** @param tickSeconds how long to wait between checks */
    public SyncWorker(UniHubService service, int tickSeconds) {
        super("UniHub-sync");
        this.service = service;
        this.tickSeconds = tickSeconds;
        setDaemon(true);   // does not keep the program alive on exit
    }

    @Override
    public void run() {
        while (running) {
            try {
                int added = service.syncDueSources();
                if (added > 0) {
                    System.out.println();
                    System.out.println("[UniHub] " + added + " new notice(s) arrived. Choose 1 to view the inbox.");
                }
            } catch (RuntimeException e) {
                System.err.println("[UniHub] Background sync problem: " + e);
            }
            try {
                Thread.sleep(tickSeconds * 1000L);
            } catch (InterruptedException e) {
                // woken up early by stopWorker()
            }
        }
    }

    /** Stops the thread at the end of the program. */
    public void stopWorker() {
        running = false;
        interrupt();
    }
}
