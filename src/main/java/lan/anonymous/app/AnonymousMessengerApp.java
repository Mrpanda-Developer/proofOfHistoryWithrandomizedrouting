package lan.anonymous.app;

import lan.anonymous.config.Configuration;
import lan.anonymous.identity.IdentityManager;
import lan.anonymous.peer.NetworkPeer;
import lan.anonymous.peer.PeerManager;
import lan.anonymous.peer.BroadcastDiscoveryStrategy;
import lan.anonymous.network.TransportNetworkManager;
import lan.anonymous.message.PrivateMessage;
import lan.anonymous.message.MessageHandler;
import lan.anonymous.message.MessageType;
import lan.anonymous.poh.ProofOfHistory;
import lan.anonymous.poh.PoHEntry;
import lan.anonymous.poh.PoHRecorder;
import lan.anonymous.poh.PoHVerifier;
import lan.anonymous.ui.UIManager;
import lan.anonymous.ui.ColoredConsole;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * AnonymousMessengerApp is the main application class that integrates all components.
 * It manages:
 * - Component initialization and lifecycle
 * - Command processing
 * - Message sending and receiving
 * - Peer discovery and management
 * - Proof of History recording
 * - User interface interaction
 * 
 * This class coordinates all the moving parts of the anonymous messenger.
 */
public class AnonymousMessengerApp implements UIManager.UICommandHandler {
    
    // ============ FIELDS ============
    
    /** Configuration */
    private Configuration config;
    
    /** Identity manager */
    private IdentityManager identityManager;
    
    /** Peer manager */
    private PeerManager peerManager;
    
    /** Transport network manager */
    private TransportNetworkManager transportNetwork;
    
    /** Message handler */
    private MessageHandler messageHandler;
    
    /** Proof of History recorder */
    private PoHRecorder pohRecorder;
    
    /** Proof of History chain */
    private ProofOfHistory poh;
    
    /** User interface manager */
    private UIManager ui;
    
    /** Broadcast discovery strategy */
    private BroadcastDiscoveryStrategy discoveryStrategy;
    
    /** Local peer reference */
    private NetworkPeer localPeer;
    
    /** Running flag */
    private final AtomicBoolean running;
    
    /** Message cache for quick lookup */
    private final Map<String, PrivateMessage> messageCache;
    
    /** Username */
    private String username;
    
    
    // ============ CONSTRUCTOR ============
    
    /**
     * Creates a new AnonymousMessengerApp.
     * 
     * @throws Exception if initialization fails
     */
    public AnonymousMessengerApp() throws Exception {
        this.running = new AtomicBoolean(false);
        this.messageCache = new ConcurrentHashMap<>();
        initialize();
    }
    
    
    // ============ INITIALIZATION ============
    
    /**
     * Initializes all components.
     * 
     * @throws Exception if initialization fails
     */
    private void initialize() throws Exception {
        ColoredConsole.info("Initializing Anonymous Messenger...");
        
        // Load configuration
        config = new Configuration();
        ColoredConsole.debug("Configuration loaded", config.isDebugEnabled());
        
        // Get username
        getUsernameFromUser();
        
        // Initialize identity manager
        identityManager = new IdentityManager();
        identityManager.setLocalUsername(username);
        identityManager.generateAnonymousIdentity();
        ColoredConsole.success("Identity created: " + identityManager.getAnonymousId());
        
        // Initialize peer manager
        peerManager = new PeerManager();
        
        // Initialize discovery strategy
        discoveryStrategy = new BroadcastDiscoveryStrategy(
            config.getBroadcastAddress().getHostAddress(),
            config.getDiscoveryPort()
        );
        
        // Create local peer
        createLocalPeer();
        
        // Initialize transport network
        transportNetwork = new TransportNetworkManager(
            null, // Node would be passed here in full implementation
            identityManager,
            config
        );
        
        // Initialize message handler
        messageHandler = new MessageHandler(null, identityManager);
        
        // Initialize Proof of History
        poh = new ProofOfHistory(
            config.getMaxPoHChainLength(),
            "SHA-256"
        );
        
        // Initialize PoH recorder
        pohRecorder = new PoHRecorder(poh, identityManager.getAnonymousId());
        if (config.getBoolean("poh.sign", false)) {
            pohRecorder.setSigningKey(identityManager.getPrivateKey());
        }
        
        // Set up connections between components
        setupComponentConnections();
        
        // Initialize UI
        ui = new UIManager();
        ui.setUsername(username);
        ui.setAnonymousId(identityManager.getAnonymousId());
        ui.setCommandHandler(this);
        ui.setColorsEnabled(config.getBoolean("ui.colors", true));
        
        ColoredConsole.success("All components initialized");
    }
    
    /**
     * Gets username from user input.
     */
    private void getUsernameFromUser() {
        java.util.Scanner scanner = new java.util.Scanner(System.in);
        System.out.print("Enter your username: ");
        this.username = scanner.nextLine().trim();
        if (username.isEmpty()) {
            username = "User" + System.currentTimeMillis() % 1000;
        }
    }
    
    /**
     * Creates the local peer representation.
     * 
     * @throws Exception if creation fails
     */
    private void createLocalPeer() throws Exception {
        localPeer = new NetworkPeer(
            "local_" + identityManager.getAnonymousId(),
            identityManager.getAnonymousId(),
            username,
            java.net.InetAddress.getLocalHost(),
            config.getDiscoveryPort(),
            config.getTransportPort()
        );
        
        localPeer.setNodeType(config.getNodeType());
        localPeer.setCapabilities(identityManager.getCapabilities());
        localPeer.setPublicKey(identityManager.getPublicKey());
    }
    
    /**
     * Sets up connections between components.
     */
    private void setupComponentConnections() {
        // Discovery strategy gets local peer info
        discoveryStrategy.setLocalPeer(localPeer);
        discoveryStrategy.setLocalCapabilities(identityManager.getCapabilities());
        
        // Add discovery listener to peer manager
        discoveryStrategy.addDiscoveryListener(new PeerDiscoveryListener());
        
        // Add message listener
        messageHandler.addListener(new MessageListener());
        
        // Set PoH recorder in components
        transportNetwork.setPoHRecorder(pohRecorder);
        messageHandler.setPoHRecorder(pohRecorder);
    }
    
    
    // ============ LIFECYCLE ============
    
    /**
     * Starts the application.
     */
    public void start() {
        if (running.get()) {
            return;
        }
        
        running.set(true);
        
        try {
            // Start components
            peerManager.start();
            discoveryStrategy.startDiscovery();
            transportNetwork.start();
            messageHandler.start();
            
            // Start UI
            ui.start();
            
            // Record startup in PoH
            pohRecorder.recordHeartbeat();
            
            ColoredConsole.success("Anonymous Messenger started");
            ui.showIdentity(identityManager.getAnonymousId(), username);
            ui.showHelp();
            
        } catch (Exception e) {
            ColoredConsole.error("Failed to start: " + e.getMessage());
            stop();
        }
    }
    
    /**
     * Stops the application.
     */
    public void stop() {
        ColoredConsole.info("Shutting down...");
        
        running.set(false);
        
        try {
            // Record shutdown
            if (pohRecorder != null) {
                pohRecorder.recordHeartbeat();
            }
            
            // Stop components in reverse order
            if (ui != null) ui.stop();
            if (messageHandler != null) messageHandler.stop();
            if (transportNetwork != null) transportNetwork.stop();
            if (discoveryStrategy != null) discoveryStrategy.stopDiscovery();
            if (peerManager != null) peerManager.stop();
            
        } catch (Exception e) {
            ColoredConsole.error("Error during shutdown: " + e.getMessage());
        }
        
        ColoredConsole.success("Goodbye!");
    }
    
    /**
     * Checks if the application is running.
     * 
     * @return true if running
     */
    public boolean isRunning() {
        return running.get();
    }
    
    
    // ============ COMMAND HANDLING ============
    
    @Override
    public boolean handleCommand(String command) {
        if (command.startsWith("/")) {
            String[] parts = command.split(" ", 2);
            String cmd = parts[0].toLowerCase();
            String args = parts.length > 1 ? parts[1] : "";
            
            switch (cmd) {
                case "/help":
                    ui.showHelp();
                    return true;
                    
                case "/peers":
                    handlePeersCommand();
                    return true;
                    
                case "/msg":
                    handleMsgCommand(args);
                    return true;
                    
                case "/reply":
                    handleReplyCommand(args);
                    return true;
                    
                case "/conv":
                    handleConversationCommand(args);
                    return true;
                    
                case "/chain":
                    handleChainCommand();
                    return true;
                    
                case "/verify":
                    handleVerifyCommand();
                    return true;
                    
                case "/stats":
                    handleStatsCommand();
                    return true;
                    
                case "/clear":
                    ui.clearScreen();
                    ui.showIdentity(identityManager.getAnonymousId(), username);
                    return true;
                    
                case "/quit":
                case "/exit":
                    stop();
                    System.exit(0);
                    return true;
                    
                default:
                    return false;
            }
        }
        
        // If not a command, treat as message to last peer? Or ignore
        ui.showWarning("Type /help for available commands");
        return true;
    }
    
    /**
     * Handles the /peers command.
     */
    private void handlePeersCommand() {
        List<NetworkPeer> peers = peerManager.getActivePeers();
        ui.showPeers(peers);
    }
    
    /**
     * Handles the /msg command.
     * Format: /msg <peerNumber> <message>
     * 
     * @param args Command arguments
     */
    private void handleMsgCommand(String args) {
        String[] parts = args.split(" ", 2);
        if (parts.length < 2) {
            ui.showError("Usage: /msg <peerNumber> <message>");
            return;
        }
        
        try {
            int peerNumber = Integer.parseInt(parts[0]) - 1;
            String messageText = parts[1];
            
            List<NetworkPeer> peers = peerManager.getActivePeers();
            if (peerNumber < 0 || peerNumber >= peers.size()) {
                ui.showError("Invalid peer number");
                return;
            }
            
            NetworkPeer recipient = peers.get(peerNumber);
            
            // Create message
            PrivateMessage message = PrivateMessage.createTextMessage(
                identityManager.getAnonymousId(),
                recipient.getAnonymousId(),
                messageText
            );
            
            // Store in cache
            messageCache.put(message.getMessageId(), message);
            
            // Send
            boolean sent = transportNetwork.sendPrivateMessage(message, recipient);
            
            if (sent) {
                ui.showOutgoingMessage(message, recipient);
                ui.showSuccess("Message sent");
            } else {
                ui.showError("Failed to send message");
            }
            
        } catch (NumberFormatException e) {
            ui.showError("Invalid peer number");
        }
    }
    
    /**
     * Handles the /reply command.
     * Format: /reply <messageId> <message>
     * 
     * @param args Command arguments
     */
    private void handleReplyCommand(String args) {
        String[] parts = args.split(" ", 2);
        if (parts.length < 2) {
            ui.showError("Usage: /reply <messageId> <message>");
            return;
        }
        
        String messageId = parts[0];
        String replyText = parts[1];
        
        PrivateMessage original = messageCache.get(messageId);
        if (original == null) {
            ui.showError("Original message not found");
            return;
        }
        
        // Find recipient (the original sender)
        String recipientId = original.getSenderId();
        NetworkPeer recipient = peerManager.getPeerByAnonymousId(recipientId);
        
        if (recipient == null) {
            ui.showError("Recipient not found");
            return;
        }
        
        // Create reply
        PrivateMessage reply = PrivateMessage.createReply(original, replyText);
        messageCache.put(reply.getMessageId(), reply);
        
        // Send
        boolean sent = transportNetwork.sendPrivateMessage(reply, recipient);
        
        if (sent) {
            ui.showOutgoingMessage(reply, recipient);
            ui.showSuccess("Reply sent");
        } else {
            ui.showError("Failed to send reply");
        }
    }
    
    /**
     * Handles the /conv command.
     * Format: /conv <peerNumber>
     * 
     * @param args Command arguments
     */
    private void handleConversationCommand(String args) {
        try {
            int peerNumber = Integer.parseInt(args) - 1;
            
            List<NetworkPeer> peers = peerManager.getActivePeers();
            if (peerNumber < 0 || peerNumber >= peers.size()) {
                ui.showError("Invalid peer number");
                return;
            }
            
            NetworkPeer peer = peers.get(peerNumber);
            
            // Get conversation
            List<PrivateMessage> conversation = messageHandler.getConversation(
                identityManager.getAnonymousId(),
                peer.getAnonymousId()
            );
            
            ui.showConversation(conversation, peer.getDisplayName());
            
        } catch (NumberFormatException e) {
            ui.showError("Usage: /conv <peerNumber>");
        }
    }
    
    /**
     * Handles the /chain command.
     */
    private void handleChainCommand() {
        List<PoHEntry> chain = poh.getChain();
        boolean isValid = poh.verifyFullChain();
        ui.showPoHChain(chain, isValid);
    }
    
    /**
     * Handles the /verify command.
     */
    private void handleVerifyCommand() {
        PoHVerifier verifier = new PoHVerifier(poh.getChain());
        verifier.verifyFullChain();
        ui.showVerificationResults(verifier);
    }
    
    /**
     * Handles the /stats command.
     */
    private void handleStatsCommand() {
        Map<String, Object> stats = new java.util.HashMap<>();
        
        // Peer stats
        stats.put("peers.total", peerManager.getPeerCount());
        stats.put("peers.active", peerManager.getActivePeerCount());
        
        // Message stats
        stats.put("messages.cached", messageCache.size());
        stats.put("messages.unread", messageHandler.getUnreadCount(identityManager.getAnonymousId()));
        
        // PoH stats
        stats.put("poh.entries", poh.getChainLength());
        stats.put("poh.valid", poh.verifyFullChain() ? "Yes" : "No");
        
        // Network stats
        stats.putAll(transportNetwork.getStatistics());
        
        ui.showStatistics(stats);
    }
    
    
    // ============ LISTENER CLASSES ============
    
    /**
     * Listener for peer discovery events.
     */
    private class PeerDiscoveryListener implements BroadcastDiscoveryStrategy.DiscoveryListener {
        
        @Override
        public void onPeerDiscovered(NetworkPeer peer) {
            peerManager.addPeer(peer);
            ui.showInfo("New peer discovered: " + peer.getDisplayName());
        }
        
        @Override
        public void onPeerLost(NetworkPeer peer) {
            peerManager.removePeer(peer.getPeerId());
            ui.showWarning("Peer lost: " + peer.getDisplayName());
        }
        
        @Override
        public void onDiscoveryError(Exception error) {
            ui.showError("Discovery error: " + error.getMessage());
        }
    }
    
    /**
     * Listener for message events.
     */
    private class MessageListener implements MessageHandler.MessageListener {
        
        @Override
        public void onMessageReceived(PrivateMessage message, NetworkPeer fromPeer) {
            messageCache.put(message.getMessageId(), message);
            ui.showIncomingMessage(message, fromPeer);
        }
        
        @Override
        public void onMessageSent(PrivateMessage message, NetworkPeer toPeer) {
            // Already handled in command
        }
        
        @Override
        public void onMessageFailed(String messageId, NetworkPeer toPeer) {
            ui.showError("Message delivery failed: " + messageId + " to " + toPeer.getDisplayName());
        }
        
        @Override
        public void onTypingIndicator(String userId, String conversationWith) {
            NetworkPeer peer = peerManager.getPeerByAnonymousId(userId);
            if (peer != null) {
                ui.showTypingIndicator(peer.getDisplayName());
            }
        }
    }
}