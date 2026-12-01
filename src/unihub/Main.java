package unihub;

import java.awt.Desktop;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.util.Scanner;
import unihub.service.SyncWorker;
import unihub.service.UniHubService;
import unihub.ui.ConsoleMenu;
import unihub.web.ApiServer;

/**
 * Starts UniHub.
 *
 * 1. Loads config.txt and every data file.
 * 2. Starts the web GUI server (http://localhost:8080) and opens the browser.
 * 3. Starts the background sync thread (Spectrum, WhatsApp, Telegram).
 * 4. Runs the Scanner text menu. Both interfaces work at the same time.
 *
 * Options: --no-browser (do not open the browser), --no-console (GUI only).
 */
public class Main {

    public static void main(String[] args) {
        boolean openBrowser = true;
        boolean useConsole = true;
        for (int i = 0; i < args.length; i++) {
            if (args[i].equals("--no-browser")) {
                openBrowser = false;
            } else if (args[i].equals("--no-console")) {
                useConsole = false;
            }
        }

        System.out.println("Starting UniHub...");
        final UniHubService service;
        try {
            // the project folder (NetBeans and run.bat both start the program there)
            service = new UniHubService(new File(".").getCanonicalFile());
        } catch (IOException e) {
            System.out.println("Could not read config.txt: " + e.getMessage());
            return;
        }
        String[] notes = service.load();
        for (int i = 0; i < notes.length; i++) {
            System.out.println("  ! " + notes[i]);
        }

        // Save everything when the window is closed or Ctrl+C is pressed.
        Runtime.getRuntime().addShutdownHook(new Thread() {
            @Override
            public void run() {
                service.saveAll();
            }
        });

        ApiServer server = new ApiServer(service, new File("web").getAbsoluteFile(), service.getPort());
        boolean guiRunning = false;
        try {
            server.start();
            guiRunning = true;
            System.out.println("GUI running at " + server.getUrl());
        } catch (IOException e) {
            System.out.println("  ! Could not start the GUI on port " + service.getPort() + " (" + e.getMessage() + ").");
            System.out.println("    Change 'port' in config.txt. The text menu below still works.");
        }

        SyncWorker worker = new SyncWorker(service, 10);
        worker.start();

        if (guiRunning && openBrowser) {
            openInBrowser(server.getUrl());
        }

        boolean exitChosen = false;
        if (useConsole) {
            ConsoleMenu menu = new ConsoleMenu(service, new Scanner(System.in), guiRunning ? server.getUrl() : "");
            exitChosen = menu.run();
        }
        if (!exitChosen && guiRunning) {
            System.out.println("UniHub keeps running for the GUI at " + server.getUrl());
            System.out.println("Close this window or press Ctrl+C to stop (your data is saved automatically).");
            waitForever();
        }

        worker.stopWorker();
        server.stop();
        service.saveAll();
        System.out.println("All data saved. Goodbye!");
        System.exit(0);
    }

    /** Opens the GUI in the default browser, or prints the address if that is not possible. */
    private static void openInBrowser(String url) {
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(new URI(url));
                return;
            }
        } catch (Exception e) {
            // fall through to the message below
        }
        System.out.println("Open " + url + " in your browser to use the GUI.");
    }

    /** Keeps the program alive while only the GUI is used. */
    private static void waitForever() {
        while (true) {
            try {
                Thread.sleep(60000);
            } catch (InterruptedException e) {
                return;
            }
        }
    }
}
