package lan.anonymous.ui;

import lan.anonymous.peer.NetworkPeer;
import lan.anonymous.message.PrivateMessage;
import lan.anonymous.message.MessageType;
import lan.anonymous.poh.PoHEntry;
import lan.anonymous.poh.PoHVerifier;

import java.util.List;
import java.util.Map;
import java.util.Scanner;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * UIManager handles all user interface interactions for the anonymous messenger.
 * It provides:
 * - Menu display and command processing
 * - Message formatting and display
 * - Peer list visualization
 * - Chain and statistics display
 * - Color-coded output for better readability
 * 
 * This class runs in its own thread and manages the console interface.
 */
public class UIManager {
    
    // ============ CONSTANTS ============
    
    /** ANSI escape codes for colors */
    private static final String RESET = "\u001B[0m";
    private static final String BLACK = "\u001B[30m";
    private static final String RED = "\u001B[31m";
    private static final String GREEN = "\u001B[32m";
    private static final String YELLOW = "\u001B[33m";
    private static final String BLUE = "\u001B[34m";
    private static final String PURPLE = "\u001B[35m";
    private static final String CYAN = "\u001B[36m";
    private static final String WHITE = "\u001B[37m";
    
    /** Bold text */
    private static final String BOLD = "\u001B[1m";
    
    /** Background colors */
    private static final String BG_BLACK = "\u001B[40m";
    private static final String BG_RED = "\u001B[41m";
    private static final String BG_GREEN = "\u001B[42m";
    private static final String BG_YELLOW = "\u001B[43m";
    private static final String BG_BLUE = "\u001B[44m";
    private static final String BG_PURPLE = "\u001B[45m";
    private static final String BG_CYAN = "\u001B[46m";
    private static final String BG_WHITE = "\u001B[47m";
    
    
    // ============ FIELDS ============
    
    /** Scanner for user input */
    private final Scanner scanner;
    
    /** Current username */
    private String username;
    
    /** Current anonymous ID */
    private String anonymousId;
    
    /** Callback interface for command handling */
    private UICommandHandler commandHandler;
    
    /** Running flag */
    private final AtomicBoolean running;
    
    /** Input thread */
    private Thread inputThread;
    
    /** Flag to enable/disable colors */
    private boolean colorsEnabled;
    
    
    // ============ CONSTRUCTOR ============
    
    /**
     * Creates a new UIManager.
     */
    public UIManager() {
        this.scanner = new Scanner(System.in);
        this.running = new AtomicBoolean(false);
        this.colorsEnabled = true;
    }
    
    
    // ============ INITIALIZATION ============
    
    /**
     * Sets the command handler for this UI.
     * 
     * @param handler The command handler
     */
    public void setCommandHandler(UICommandHandler handler) {
        this.commandHandler = handler;
    }
    
    /**
     * Sets the username.
     * 
     * @param username The username
     */
    public void setUsername(String username) {
        this.username = username;
    }
    
    /**
     * Sets the anonymous ID.
     * 
     * @param anonymousId The anonymous ID
     */
    public void setAnonymousId(String anonymousId) {
        this.anonymousId = anonymousId;
    }
    
    /**
     * Enables or disables colored output.
     * 
     * @param enabled true to enable colors
     */
    public void setColorsEnabled(boolean enabled) {
        this.colorsEnabled = enabled;
    }
    
    
    // ============ LIFECYCLE ============
    
    /**
     * Starts the UI manager and begins reading user input.
     */
    public void start() {
        if (running.get()) {
            return;
        }
        
        running.set(true);
        
        // Clear screen and show welcome
        clearScreen();
        showWelcome();
        
        // Start input thread
        inputThread = new Thread(this::inputLoop);
        inputThread.setDaemon(true);
        inputThread.start();
    }
    
    /**
     * Stops the UI manager.
     */
    public void stop() {
        running.set(false);
        if (inputThread != null) {
            inputThread.interrupt();
        }
    }
    
    /**
     * Main input loop that reads and processes user commands.
     */
    private void inputLoop() {
        while (running.get()) {
            try {
                // Show prompt
                System.out.print(colorize(CYAN, "\n[" + username + "@anon]➤ ") + RESET);
                
                // Read input
                String input = scanner.nextLine().trim();
                
                if (input.isEmpty()) {
                    continue;
                }
                
                // Process command
                if (commandHandler != null) {
                    boolean handled = commandHandler.handleCommand(input);
                    if (!handled) {
                        printUnknownCommand(input);
                    }
                }
                
            } catch (Exception e) {
                printError("Input error: " + e.getMessage());
            }
        }
    }
    
    
    // ============ DISPLAY METHODS ============
    
    /**
     * Shows the welcome screen.
     */
    public void showWelcome() {
        String welcome = 
            "\n" +
            "╔══════════════════════════════════════════════════════════╗\n" +
            "║            ANONYMOUS (LAN MESSENGER TO:DO I thought of the name MAHORAGA or smt)                   ║\n" +
            "║     Secure • Anonymous • Proof of History               ║\n" +
            "╚══════════════════════════════════════════════════════════╝\n";
        
        System.out.println(colorize(CYAN + BOLD, welcome));
    }
    
    /**
     * Shows the help menu.
     */
    public void showHelp() {
        String help = 
            "\n" + BOLD + " AVAILABLE COMMANDS" + RESET + "\n" +
            "────────────────────────────────────\n" +
            colorize(GREEN, "  /help") + "              - Show this help menu\n" +
            colorize(GREEN, "  /peers") + "             - List all discovered peers\n" +
            colorize(GREEN, "  /msg <id> <text>") + "   - Send private message to peer\n" +
            colorize(GREEN, "  /reply <id> <text>") + " - Reply to a message\n" +
            colorize(GREEN, "  /conv <id>") + "         - Show conversation with peer\n" +
            colorize(GREEN, "  /chain") + "              - Show Proof of History chain\n" +
            colorize(GREEN, "  /verify") + "             - Verify chain integrity\n" +
            colorize(GREEN, "  /stats") + "              - Show network statistics\n" +
            colorize(GREEN, "  /clear") + "              - Clear screen\n" +
            colorize(GREEN, "  /quit") + "               - Exit application\n" +
            "────────────────────────────────────\n";
        
        System.out.println(help);
    }
    
    /**
     * Shows the user's identity information.
     * 
     * @param anonymousId The anonymous ID
     * @param username The username
     */
    public void showIdentity(String anonymousId, String username) {
        System.out.println("\n" + BOLD + "YOUR IDENTITY" + RESET);
        System.out.println("────────────────────────────────────");
        System.out.println(colorize(CYAN, "  Username:     ") + username);
        System.out.println(colorize(CYAN, "  Anonymous ID: ") + anonymousId);
        System.out.println(colorize(CYAN, "  Status:       ") + colorize(GREEN, "✓ ANONYMOUS on LAN"));
        System.out.println("────────────────────────────────────\n");
    }
    
    /**
     * Shows the list of discovered peers.
     * 
     * @param peers List of peers
     */
    public void showPeers(List<NetworkPeer> peers) {
        if (peers.isEmpty()) {
            System.out.println(colorize(YELLOW, "\n⚠ No peers discovered yet."));
            return;
        }
        
        System.out.println("\n" + BOLD + "DISCOVERED PEERS" + RESET);
        System.out.println("────────────────────────────────────");
        
        int index = 1;
        for (NetworkPeer peer : peers) {
            String status = peer.isActive() ? colorize(GREEN, "● ACTIVE") : colorize(RED, "○ INACTIVE");
            String type = peer.getNodeType().toString();
            String reliability = peer.getReliability() + "%";
            
            System.out.printf("  %d. " + colorize(CYAN, "%s") + " (%s)\n", 
                index++, peer.getDisplayName(), peer.getAnonymousId());
            System.out.printf("     ├─ Status: %s\n", status);
            System.out.printf("     ├─ Type: %s\n", type);
            System.out.printf("     ├─ Address: %s\n", peer.getAddressString());
            System.out.printf("     └─ Reliability: %s\n", reliability);
        }
        
        System.out.println("────────────────────────────────────");
        System.out.println(colorize(CYAN, "  Use /msg <number> <text> to send a message\n"));
    }
    
    /**
     * Displays an incoming message.
     * 
     * @param message The received message
     * @param fromPeer The sender
     */
    public void showIncomingMessage(PrivateMessage message, NetworkPeer fromPeer) {
        String timestamp = new java.text.SimpleDateFormat("HH:mm:ss")
            .format(new java.util.Date(message.getTimestamp()));
        
        String sender = fromPeer != null ? fromPeer.getDisplayName() : message.getSenderId();
        String content = message.getContentAsString();
        String type = message.getType().toString();
        
        System.out.println("\n" + colorize(PURPLE, "[" + timestamp + "] " + BOLD + sender + RESET));
        
        if (message.isReply()) {
            System.out.println(colorize(CYAN, "   ↳ Reply to: " + message.getReplyToId()));
        }
        
        System.out.println("   " + content);
        
        if (message.getType() == MessageType.SYSTEM) {
            System.out.println(colorize(YELLOW, "   [SYSTEM MESSAGE]"));
        }
    }
    
    /**
     * Displays an outgoing message.
     * 
     * @param message The sent message
     * @param toPeer The recipient
     */
    public void showOutgoingMessage(PrivateMessage message, NetworkPeer toPeer) {
        String timestamp = new java.text.SimpleDateFormat("HH:mm:ss")
            .format(new java.util.Date(message.getTimestamp()));
        
        String content = message.getContentAsString();
        
        System.out.println("\n" + colorize(GREEN, "✉ [" + timestamp + "] " + BOLD + "To: " + 
                          toPeer.getDisplayName() + RESET));
        System.out.println("   " + content);
    }
    
    /**
     * Shows a conversation with a peer.
     * 
     * @param messages List of messages in the conversation
     * @param peerName Name of the peer
     */
    public void showConversation(List<PrivateMessage> messages, String peerName) {
        if (messages.isEmpty()) {
            System.out.println(colorize(YELLOW, "\n⚠ No messages in this conversation."));
            return;
        }
        
        System.out.println("\n" + BOLD + "CONVERSATION WITH " + peerName + RESET);
        System.out.println("────────────────────────────────────");
        
        for (PrivateMessage msg : messages) {
            String timestamp = new java.text.SimpleDateFormat("HH:mm:ss")
                .format(new java.util.Date(msg.getTimestamp()));
            
            String sender = msg.getSenderId().equals(anonymousId) ? "You" : peerName;
            String content = msg.getContentAsString();
            String read = msg.isRead() ? colorize(GREEN, "✓") : "";
            
            if (msg.getSenderId().equals(anonymousId)) {
                System.out.printf("  " + colorize(GREEN, "[%s] You:") + " %s %s\n", 
                    timestamp, content, read);
            } else {
                System.out.printf("  " + colorize(PURPLE, "[%s] %s:") + " %s\n", 
                    timestamp, sender, content);
            }
            
            if (msg.isReply()) {
                System.out.println(colorize(CYAN, "     ↳ In reply to: " + msg.getReplyToId()));
            }
        }
        
        System.out.println("────────────────────────────────────");
    }
    
    /**
     * Shows the Proof of History chain.
     * 
     * @param chain List of PoH entries
     * @param isValid Whether the chain is valid
     */
    public void showPoHChain(List<PoHEntry> chain, boolean isValid) {
        System.out.println("\n" + BOLD + "⛓ PROOF OF HISTORY CHAIN" + RESET);
        System.out.println("────────────────────────────────────");
        
        String validity = isValid ? colorize(GREEN, "✓ VALID") : colorize(RED, "✗ INVALID");
        System.out.println("Chain status: " + validity);
        System.out.println("Total entries: " + chain.size());
        System.out.println();
        
        // Show last 10 entries
        int start = Math.max(0, chain.size() - 10);
        for (int i = start; i < chain.size(); i++) {
            PoHEntry entry = chain.get(i);
            String entryStr = String.format("[%d] %s | %s | %s",
                entry.getSequenceNumber(),
                new java.text.SimpleDateFormat("HH:mm:ss.SSS")
                    .format(new java.util.Date(entry.getTimestamp())),
                entry.getEntryType(),
                entry.getData().length() > 50 ? 
                    entry.getData().substring(0, 47) + "..." : entry.getData()
            );
            
            System.out.println("  " + colorize(CYAN, entryStr));
        }
        
        if (chain.size() > 10) {
            System.out.println(colorize(YELLOW, "  ... and " + (chain.size() - 10) + " more entries"));
        }
        
        System.out.println("────────────────────────────────────");
    }
    
    /**
     * Shows verification results.
     * 
     * @param verifier The PoH verifier
     */
    public void showVerificationResults(PoHVerifier verifier) {
        System.out.println("\n" + BOLD + " CHAIN VERIFICATION RESULTS" + RESET);
        System.out.println("────────────────────────────────────");
        
        Map<String, Object> stats = verifier.getStatistics();
        
        boolean isValid = (boolean) stats.getOrDefault("valid", false);
        System.out.println("Status: " + (isValid ? colorize(GREEN, "✓ VALID") : colorize(RED, "✗ INVALID")));
        System.out.println("Total entries: " + stats.get("totalEntries"));
        System.out.println("Valid entries: " + stats.get("validCount"));
        System.out.println("Invalid entries: " + stats.get("invalidCount"));
        System.out.printf("Validity: %.2f%%\n", stats.get("validPercentage"));
        System.out.println("Issues found: " + stats.get("issuesFound"));
        System.out.println("Verification time: " + stats.get("verificationTimeMs") + "ms");
        
        System.out.println("\n" + verifier.generateSummary());
        System.out.println("────────────────────────────────────");
    }
    
    /**
     * Shows network statistics.
     * 
     * @param stats Map of statistics
     */
    public void showStatistics(Map<String, Object> stats) {
        System.out.println("\n" + BOLD + "NETWORK STATISTICS" + RESET);
        System.out.println("────────────────────────────────────");
        
        for (Map.Entry<String, Object> entry : stats.entrySet()) {
            String key = entry.getKey().replace('.', ' ');
            String value = String.valueOf(entry.getValue());
            
            System.out.printf("  %-20s: %s\n", 
                colorize(CYAN, key), 
                colorize(WHITE, value)
            );
        }
        
        System.out.println("────────────────────────────────────");
    }
    
    /**
     * Shows an error message.
     * 
     * @param message The error message
     */
    public void showError(String message) {
        System.out.println(colorize(RED, "\n ERROR: " + message));
    }
    
    /**
     * Shows a success message.
     * 
     * @param message The success message
     */
    public void showSuccess(String message) {
        System.out.println(colorize(GREEN, "\n✓ " + message));
    }
    
    /**
     * Shows a warning message.
     * 
     * @param message The warning message
     */
    public void showWarning(String message) {
        System.out.println(colorize(YELLOW, "\n⚠ " + message));
    }
    
    /**
     * Shows an info message.
     * 
     * @param message The info message
     */
    public void showInfo(String message) {
        System.out.println(colorize(CYAN, "\nℹ " + message));
    }
    
    /**
     * Shows a typing indicator.
     * 
     * @param peerName The peer who is typing
     */
    public void showTypingIndicator(String peerName) {
        System.out.println(colorize(PURPLE, "\n✎ " + peerName + " is typing..."));
    }
    
    /**
     * Prints an unknown command message.
     * 
     * @param command The unknown command
     */
    private void printUnknownCommand(String command) {
        System.out.println(colorize(YELLOW, "Unknown command: '" + command + "'. Type /help for available commands."));
    }
    
    
    // ============ INPUT METHODS ============
    
    /**
     * Prompts the user for input.
     * 
     * @param prompt The prompt to display
     * @return The user's input
     */
    public String prompt(String prompt) {
        System.out.print(colorize(CYAN, prompt) + " ");
        return scanner.nextLine().trim();
    }
    
    /**
     * Prompts the user for a yes/no answer.
     * 
     * @param prompt The prompt to display
     * @return true if yes, false if no
     */
    public boolean promptYesNo(String prompt) {
        System.out.print(colorize(CYAN, prompt + " (y/n): ") + " ");
        String answer = scanner.nextLine().trim().toLowerCase();
        return answer.startsWith("y");
    }
    
    /**
     * Waits for the user to press Enter.
     * 
     * @param message The message to display
     */
    public void pressEnterToContinue(String message) {
        System.out.print(colorize(CYAN, message + " (Press Enter)"));
        scanner.nextLine();
    }
    
    
    // ============ UTILITY METHODS ============
    
    /**
     * Clears the console screen.
     */
    public void clearScreen() {
        if (colorsEnabled) {
            System.out.print("\033[H\033[2J");
            System.out.flush();
        } else {
            for (int i = 0; i < 50; i++) System.out.println();
        }
    }
    
    /**
     * Applies color to text if colors are enabled.
     * 
     * @param color The ANSI color code
     * @param text The text to color
     * @return Colored text
     */
    private String colorize(String color, String text) {
        if (colorsEnabled) {
            return color + text + RESET;
        }
        return text;
    }
    
    /**
     * Prints a horizontal line.
     */
    public void printLine() {
        System.out.println("────────────────────────────────────");
    }
    
    /**
     * Prints a header.
     * 
     * @param title The header title
     */
    public void printHeader(String title) {
        System.out.println("\n" + BOLD + title + RESET);
        printLine();
    }
    
    
    // ============ INNER INTERFACE ============
    
    /**
     * Interface for handling user commands.
     */
    public interface UICommandHandler {
        /**
         * Handles a user command.
         * 
         * @param command The command string
         * @return true if the command was handled
         */
        boolean handleCommand(String command);
    }
}