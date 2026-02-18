package lan.anonymous.app;

import lan.anonymous.ui.ColoredConsole;

/**
 * Main entry point for the Anonymous LAN Messenger application.
 * 
 * This class handles:
 * - Application startup
 * - Shutdown hook registration
 * - Error handling
 * - Command line arguments
 */
public class Main {
    
    /**
     * Main method - application entry point.
     * 
     * @param args Command line arguments
     */
    public static void main(String[] args) {
        try {
            // Parse command line arguments
            parseArguments(args);
            
            // Display startup banner
            displayBanner();
            
            // Create and start the application
            AnonymousMessengerApp app = new AnonymousMessengerApp();
            
            // Register shutdown hook for clean termination
            registerShutdownHook(app);
            
            // Start the application
            app.start();
            
        } catch (Exception e) {
            ColoredConsole.error("Fatal error: " + e.getMessage());
            e.printStackTrace();
            System.exit(1);
        }
    }
    
    /**
     * Parses command line arguments.
     * 
     * @param args Command line arguments
     */
    private static void parseArguments(String[] args) {
        for (int i = 0; i < args.length; i++) {
            switch (args[i].toLowerCase()) {
                case "--help":
                case "-h":
                    printHelp();
                    System.exit(0);
                    break;
                    
                case "--version":
                case "-v":
                    printVersion();
                    System.exit(0);
                    break;
                    
                case "--no-color":
                    ColoredConsole.setColorsEnabled(false);
                    break;
                    
                case "--config":
                    if (i + 1 < args.length) {
                        System.setProperty("lan.anonymous.config", args[++i]);
                    }
                    break;
                    
                default:
                    // Ignore unknown arguments
                    break;
            }
        }
    }
    
    /**
     * Displays the application banner.
     * TO:DO we have to update this banner and name cause the name is really bad
     */
    private static void displayBanner() {
        String banner = 
            "\n" +
            "╔══════════════════════════════════════════════════════════╗\n" +
            "║      ANONYMOUS (LAN MESSENGER) - PROOF OF HISTORY      ║\n" +
            "║         Secure • Anonymous • Verifiable                 ║\n" +
            "║                    Version 1.0.0                        ║\n" +
            "╚══════════════════════════════════════════════════════════╝\n";
        
        System.out.println(ColoredConsole.colorize(ColoredConsole.CYAN + ColoredConsole.BOLD, banner));
    }
    
    /**
     * Prints help information.
     */
    private static void printHelp() {
        System.out.println("Anonymous LAN Messenger - Help");
        System.out.println();
        System.out.println("Usage: java -jar anonymous-messenger.jar [options]");
        System.out.println();
        System.out.println("Options:");
        System.out.println("  --help, -h          Show this help message");
        System.out.println("  --version, -v       Show version information");
        System.out.println("  --no-color          Disable colored output");
        System.out.println("  --config <file>     Use specified configuration file");
        System.out.println();
    }
    
    /**
     * Prints version information.
     */
    private static void printVersion() {
        System.out.println("Mahoraga version 1.0.0");
    }
    
    /**
     * Registers a shutdown hook to ensure clean termination.
     * 
     * @param app The application instance
     */
    private static void registerShutdownHook(AnonymousMessengerApp app) {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            if (app.isRunning()) {
                System.out.println("\n" + ColoredConsole.colorize(ColoredConsole.YELLOW, 
                    "Received shutdown signal, cleaning up..."));
                app.stop();
            }
        }));
    }
}