package lan.anonymous.core;

import lan.anonymous.peer.NetworkPeer;
import lan.anonymous.message.NodeMessage;
import lan.anonymous.transport.TransportRouter;
import lan.anonymous.config.Configuration;

import java.net.InetAddress;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Abstract base class for all nodes in the anonymous network.
 * Provides common functionality that every node needs:
 * - Node identity and state management
 * - Peer discovery and tracking
 * - Event notification system
 * - Thread management
 * - Metrics collection
 * - Logging
 * 
 * Subclasses must implement the abstract methods to provide
 * node-specific behavior.
 */
public abstract class AbstractNode implements Node {
    
    // ============ CONSTANTS ============
    
    /** Time in seconds before a peer is considered inactive */
    protected static final int PEER_TIMEOUT_SECONDS = 60;
    
    /** Time in seconds between peer cleanup runs */
    protected static final int PEER_CLEANUP_INTERVAL = 30;
    
    /** Time in seconds between heartbeat broadcasts */
    protected static final int HEARTBEAT_INTERVAL = 10;
    
    /** Maximum number of concurrent connections */
    protected static final int DEFAULT_MAX_CONNECTIONS = 50;
    
    
    // ============ NODE IDENTITY ============
    
    /** Unique identifier for this node */
    protected final String nodeId;
    
    /** Type of this node */
    protected final NodeType nodeType;
    
    /** Capabilities of this node */
    protected final NodeCapabilities capabilities;
    
    /** Current status of the node */
    protected volatile NodeStatus status;
    
    /** Flag indicating if the node is running */
    protected final AtomicBoolean running;
    
    
    // ============ PEER MANAGEMENT ============
    
    /** Map of peer ID to peer object */
    protected final Map<String, NetworkPeer> peers;
    
    /** Map of IP address to peer for quick lookup */
    protected final Map<InetAddress, NetworkPeer> peersByAddress;
    
    /** Map of peer ID to last seen timestamp */
    protected final Map<String, Instant> peerLastSeen;
    
    /** Lock for peer operations */
    protected final Object peerLock;
    
    
    // ============ MESSAGE HANDLING ============
    
    /** Transport router for sending/receiving messages */
    protected TransportRouter transportRouter;
    
    /** Queue for incoming messages */
    protected final BlockingQueue<NodeMessage> messageQueue;
    
    /** Thread pool for message processing */
    protected final ExecutorService messageExecutor;
    
    
    // ============ EVENT SYSTEM ============
    
    /** List of registered event listeners */
    protected final List<NodeListener> listeners;
    
    /** Lock for listener operations */
    protected final Object listenerLock;
    
    
    // ============ THREAD MANAGEMENT ============
    
    /** General purpose thread pool */
    protected final ExecutorService executorService;
    
    /** Scheduled thread pool for periodic tasks */
    protected final ScheduledExecutorService scheduler;
    
    
    // ============ CONFIGURATION ============
    
    /** Node configuration */
    protected final Configuration config;
    
    
    // ============ METRICS ============
    
    /** Map of metric names to values */
    protected final Map<String, AtomicLong> metrics;
    
    /** Node start time for uptime calculation */
    protected final long startTime;
    
    
    // ============ CONSTRUCTOR ============
    
    /**
     * Constructs a new AbstractNode with the given configuration and type.
     * 
     * @param config The configuration for this node
     * @param nodeType The type of node to create
     */
    public AbstractNode(Configuration config, NodeType nodeType) {
        // Basic identity
        this.nodeId = generateNodeId();
        this.nodeType = nodeType;
        this.config = config;
        this.status = NodeStatus.BOOTING;
        this.running = new AtomicBoolean(false);
        this.startTime = System.currentTimeMillis();
        
        // Capabilities based on node type
        this.capabilities = initializeCapabilities();
        
        // Peer management
        this.peers = new ConcurrentHashMap<>();
        this.peersByAddress = new ConcurrentHashMap<>();
        this.peerLastSeen = new ConcurrentHashMap<>();
        this.peerLock = new Object();
        
        // Message handling
        this.messageQueue = new LinkedBlockingQueue<>();
        this.messageExecutor = Executors.newSingleThreadExecutor();
        
        // Event system
        this.listeners = new CopyOnWriteArrayList<>();
        this.listenerLock = new Object();
        
        // Thread pools
        int threadPoolSize = config.getInt("thread.pool.size", 10);
        this.executorService = Executors.newFixedThreadPool(threadPoolSize);
        this.scheduler = Executors.newScheduledThreadPool(3);
        
        // Metrics
        this.metrics = new ConcurrentHashMap<>();
        initializeMetrics();
    }
    
    
    // ============ ABSTRACT METHODS ============
    
    /**
     * Initialize node-specific components.
     * Called during node startup.
     * 
     * @throws Exception if initialization fails
     */
    protected abstract void initialize() throws Exception;
    
    /**
     * Clean up node-specific resources.
     * Called during node shutdown.
     * 
     * @throws Exception if cleanup fails
     */
    protected abstract void cleanup() throws Exception;
    
    /**
     * Process an incoming message.
     * This method is called when a message is received from a peer.
     * 
     * @param message The received message
     * @param fromPeer The peer that sent the message
     */
    protected abstract void processIncomingMessage(NodeMessage message, NetworkPeer fromPeer);
    
    /**
     * Determine if a peer should be accepted.
     * Allows subclasses to implement peer filtering.
     * 
     * @param peer The peer to check
     * @return true if the peer should be accepted, false otherwise
     */
    protected abstract boolean acceptPeer(NetworkPeer peer);
    
    /**
     * Get the transport router for this node.
     * 
     * @return The transport router
     */
    protected abstract TransportRouter getTransportRouter();
    
    
    // ============ NODE INTERFACE IMPLEMENTATION ============
    
    @Override
    public String getNodeId() {
        return nodeId;
    }
    
    @Override
    public NodeType getNodeType() {
        return nodeType;
    }
    
    @Override
    public NodeStatus getStatus() {
        return status;
    }
    
    @Override
    public NodeCapabilities getCapabilities() {
        return capabilities;
    }
    
    @Override
    public void registerListener(NodeListener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
            logDebug("Listener registered: " + listener.getClass().getSimpleName());
        }
    }
    
    @Override
    public void unregisterListener(NodeListener listener) {
        if (listeners.remove(listener)) {
            logDebug("Listener unregistered: " + listener.getClass().getSimpleName());
        }
    }
    
    @Override
    public boolean sendMessage(NodeMessage message, NetworkPeer targetPeer) {
        if (!isRunning()) {
            logWarning("Cannot send message: node is not running");
            return false;
        }
        
        if (targetPeer == null) {
            logWarning("Cannot send message: target peer is null");
            return false;
        }
        
        try {
            // Get or create transport channel
            if (transportRouter == null) {
                transportRouter = getTransportRouter();
            }
            
            // Send the message
            boolean sent = transportRouter.sendMessage(message, targetPeer);
            
            if (sent) {
                incrementMetric("messages.sent");
                logDebug("Message sent to " + targetPeer.getDisplayName());
            } else {
                incrementMetric("messages.send.failed");
                logWarning("Failed to send message to " + targetPeer.getDisplayName());
            }
            
            return sent;
            
        } catch (Exception e) {
            incrementMetric("messages.send.error");
            logError("Error sending message to " + targetPeer.getDisplayName(), e);
            return false;
        }
    }
    
    @Override
    public void broadcastMessage(NodeMessage message) {
        if (!isRunning()) {
            logWarning("Cannot broadcast: node is not running");
            return;
        }
        
        List<NetworkPeer> activePeers = getActivePeers();
        int successCount = 0;
        
        for (NetworkPeer peer : activePeers) {
            if (sendMessage(message, peer)) {
                successCount++;
            }
        }
        
        logDebug("Broadcast sent to " + successCount + "/" + activePeers.size() + " peers");
    }
    
    @Override
    public List<NetworkPeer> getActivePeers() {
        List<NetworkPeer> active = new ArrayList<>();
        Instant cutoff = Instant.now().minusSeconds(PEER_TIMEOUT_SECONDS);
        
        for (NetworkPeer peer : peers.values()) {
            Instant lastSeen = peerLastSeen.get(peer.getPeerId());
            if (lastSeen != null && lastSeen.isAfter(cutoff)) {
                active.add(peer);
            }
        }
        
        return active;
    }
    
    @Override
    public NetworkPeer getPeer(String peerId) {
        return peers.get(peerId);
    }
    
    
    // ============ NODE LIFECYCLE ============
    
    /**
     * Starts the node and all its components.
     * 
     * @throws Exception if startup fails
     */
    @Override
    public void start() throws Exception {
        if (running.get()) {
            logInfo("Node is already running");
            return;
        }
        
        logInfo("Starting node: " + nodeId + " (Type: " + nodeType + ")");
        status = NodeStatus.BOOTING;
        
        try {
            // Initialize node-specific components
            initialize();
            
            // Get transport router
            this.transportRouter = getTransportRouter();
            
            // Start message processor
            startMessageProcessor();
            
            // Start peer monitoring
            startPeerMonitoring();
            
            // Start heartbeat
            startHeartbeat();
            
            // Mark as running
            running.set(true);
            status = NodeStatus.RUNNING;
            
            // Notify listeners
            notifyListeners(NodeEvent.started(this));
            
            logInfo("Node started successfully");
            
        } catch (Exception e) {
            status = NodeStatus.ERROR;
            logError("Failed to start node", e);
            notifyListeners(NodeEvent.error(this, e));
            throw e;
        }
    }
    
    /**
     * Stops the node and cleans up resources.
     * 
     * @throws Exception if shutdown fails
     */
    @Override
    public void stop() throws Exception {
        if (!running.get()) {
            return;
        }
        
        logInfo("Stopping node: " + nodeId);
        status = NodeStatus.STOPPING;
        running.set(false);
        
        try {
            // Stop periodic tasks
            scheduler.shutdown();
            
            // Stop message processor
            messageExecutor.shutdown();
            
            // Stop transport router
            if (transportRouter != null) {
                transportRouter.stop();
            }
            
            // Shutdown thread pools
            executorService.shutdown();
            
            // Wait for termination
            if (!executorService.awaitTermination(5, TimeUnit.SECONDS)) {
                executorService.shutdownNow();
            }
            
            if (!messageExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                messageExecutor.shutdownNow();
            }
            
            if (!scheduler.awaitTermination(5, TimeUnit.SECONDS)) {
                scheduler.shutdownNow();
            }
            
            // Clean up node-specific resources
            cleanup();
            
            // Clear peer data
            peers.clear();
            peersByAddress.clear();
            peerLastSeen.clear();
            
            status = NodeStatus.STOPPED;
            
            // Notify listeners
            notifyListeners(NodeEvent.stopped(this));
            
            logInfo("Node stopped successfully");
            
        } catch (Exception e) {
            status = NodeStatus.ERROR;
            logError("Error during shutdown", e);
            notifyListeners(NodeEvent.error(this, e));
            throw e;
        }
    }
    
    
    // ============ PEER MANAGEMENT ============
    
    /**
     * Adds a new peer to the peer list.
     * 
     * @param peer The peer to add
     */
    protected void addPeer(NetworkPeer peer) {
        if (peer == null) return;
        
        synchronized (peerLock) {
            // Check if we already have this peer
            if (peers.containsKey(peer.getPeerId())) {
                updatePeerLastSeen(peer.getPeerId());
                return;
            }
            
            // Check if we should accept this peer
            if (!acceptPeer(peer)) {
                logDebug("Peer not accepted: " + peer.getDisplayName());
                return;
            }
            
            // Check connection limit
            if (peers.size() >= getMaxConnections()) {
                logWarning("Max connections reached, rejecting peer: " + peer.getDisplayName());
                return;
            }
            
            // Add the peer
            peers.put(peer.getPeerId(), peer);
            peersByAddress.put(peer.getAddress(), peer);
            peerLastSeen.put(peer.getPeerId(), Instant.now());
            
            logInfo("New peer added: " + peer.getDisplayName() + " (ID: " + peer.getPeerId() + ")");
            
            // Update metrics
            setMetric("peers.total", peers.size());
            
            // Notify listeners
            notifyListeners(NodeEvent.peerDiscovered(peer));
        }
    }
    
    /**
     * Removes a peer from the peer list.
     * 
     * @param peerId The ID of the peer to remove
     */
    protected void removePeer(String peerId) {
        synchronized (peerLock) {
            NetworkPeer peer = peers.remove(peerId);
            if (peer != null) {
                peersByAddress.remove(peer.getAddress());
                peerLastSeen.remove(peerId);
                
                logInfo("Peer removed: " + peer.getDisplayName());
                
                // Update metrics
                setMetric("peers.total", peers.size());
                
                // Notify listeners
                notifyListeners(NodeEvent.peerLost(peer));
            }
        }
    }
    
    /**
     * Updates the last seen timestamp for a peer.
     * 
     * @param peerId The ID of the peer
     */
    protected void updatePeerLastSeen(String peerId) {
        peerLastSeen.put(peerId, Instant.now());
    }
    
    /**
     * Gets a peer by its IP address.
     * 
     * @param address The IP address
     * @return The peer, or null if not found
     */
    protected NetworkPeer getPeerByAddress(InetAddress address) {
        return peersByAddress.get(address);
    }
    
    /**
     * Gets all peers (including inactive ones).
     * 
     * @return List of all peers
     */
    protected List<NetworkPeer> getAllPeers() {
        return new ArrayList<>(peers.values());
    }
    
    /**
     * Gets peers that can act as entry nodes.
     * 
     * @return List of entry-capable peers
     */
    protected List<NetworkPeer> getEntryPeers() {
        return getPeersByCapability("entry");
    }
    
    /**
     * Gets peers that can act as mix nodes.
     * 
     * @return List of mix-capable peers
     */
    protected List<NetworkPeer> getMixPeers() {
        return getPeersByCapability("mix");
    }
    
    /**
     * Gets peers that can act as exit nodes.
     * 
     * @return List of exit-capable peers
     */
    protected List<NetworkPeer> getExitPeers() {
        return getPeersByCapability("exit");
    }
    
    /**
     * Gets peers with a specific capability.
     * 
     * @param capability The capability to filter by ("entry", "mix", "exit")
     * @return List of peers with that capability
     */
    protected List<NetworkPeer> getPeersByCapability(String capability) {
        List<NetworkPeer> result = new ArrayList<>();
        
        for (NetworkPeer peer : getActivePeers()) {
            NodeCapabilities caps = peer.getCapabilities();
            if (caps == null) continue;
            
            switch (capability.toLowerCase()) {
                case "entry":
                    if (caps.canActAsEntry()) result.add(peer);
                    break;
                case "mix":
                    if (caps.canActAsMix()) result.add(peer);
                    break;
                case "exit":
                    if (caps.canActAsExit()) result.add(peer);
                    break;
            }
        }
        
        return result;
    }
    
    
    // ============ MESSAGE HANDLING ============
    
    /**
     * Called when a message is received from a peer.
     * Queues the message for processing.
     * 
     * @param message The received message
     * @param fromPeer The peer that sent the message
     */
    public void onMessageReceived(NodeMessage message, NetworkPeer fromPeer) {
        if (message == null || fromPeer == null) return;
        
        // Update last seen
        updatePeerLastSeen(fromPeer.getPeerId());
        
        // Queue for processing
        messageQueue.offer(message);
        
        // Update metrics
        incrementMetric("messages.received");
        
        logDebug("Message queued from " + fromPeer.getDisplayName());
    }
    
    /**
     * Starts the message processor thread.
     */
    private void startMessageProcessor() {
        messageExecutor.submit(() -> {
            while (running.get()) {
                try {
                    NodeMessage message = messageQueue.poll(1, TimeUnit.SECONDS);
                    if (message != null) {
                        processMessage(message);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                } catch (Exception e) {
                    logError("Error processing message", e);
                }
            }
        });
        
        logDebug("Message processor started");
    }
    
    /**
     * Processes a single message by finding the sender and
     * delegating to processIncomingMessage.
     * 
     * @param message The message to process
     */
    private void processMessage(NodeMessage message) {
        // Find the sender peer
        NetworkPeer sender = getPeer(message.getSenderId());
        if (sender == null) {
            logWarning("Received message from unknown sender: " + message.getSenderId());
            return;
        }
        
        // Delegate to subclass
        processIncomingMessage(message, sender);
    }
    
    
    // ============ BACKGROUND TASKS ============
    
    /**
     * Starts the peer monitoring task that removes inactive peers.
     */
    private void startPeerMonitoring() {
        scheduler.scheduleAtFixedRate(() -> {
            try {
                cleanupInactivePeers();
            } catch (Exception e) {
                logError("Error in peer monitoring", e);
            }
        }, PEER_CLEANUP_INTERVAL, PEER_CLEANUP_INTERVAL, TimeUnit.SECONDS);
        
        logDebug("Peer monitoring started (interval: " + PEER_CLEANUP_INTERVAL + "s)");
    }
    
    /**
     * Removes peers that haven't been seen for longer than the timeout.
     */
    private void cleanupInactivePeers() {
        Instant cutoff = Instant.now().minusSeconds(PEER_TIMEOUT_SECONDS);
        List<String> toRemove = new ArrayList<>();
        
        for (Map.Entry<String, Instant> entry : peerLastSeen.entrySet()) {
            if (entry.getValue().isBefore(cutoff)) {
                toRemove.add(entry.getKey());
            }
        }
        
        for (String peerId : toRemove) {
            removePeer(peerId);
        }
        
        if (!toRemove.isEmpty()) {
            logDebug("Cleaned up " + toRemove.size() + " inactive peers");
        }
        
        // Update metrics
        setMetric("peers.active", getActivePeers().size());
    }
    
    /**
     * Starts the heartbeat task that announces this node to the network.
     */
    private void startHeartbeat() {
        scheduler.scheduleAtFixedRate(() -> {
            try {
                sendHeartbeat();
            } catch (Exception e) {
                logError("Error in heartbeat", e);
            }
        }, HEARTBEAT_INTERVAL, HEARTBEAT_INTERVAL, TimeUnit.SECONDS);
        
        logDebug("Heartbeat started (interval: " + HEARTBEAT_INTERVAL + "s)");
    }
    
    /**
     * Sends a heartbeat message to all connected peers.
     * Subclasses can override this to send additional information.
     */
    protected void sendHeartbeat() {
        // Default implementation does nothing
        // Subclasses should override to send actual heartbeats
    }
    
    
    // ============ EVENT NOTIFICATION ============
    
    /**
     * Notifies all registered listeners of an event.
     * 
     * @param event The event to notify about
     */
    protected void notifyListeners(NodeEvent event) {
        for (NodeListener listener : listeners) {
            try {
                switch (event.getType()) {
                    case STARTED:
                        listener.onNodeStarted(event.getNode());
                        break;
                    case STOPPED:
                        listener.onNodeStopped(event.getNode());
                        break;
                    case ERROR:
                        listener.onNodeError(event.getNode(), event.getError());
                        break;
                    case MESSAGE:
                        listener.onMessageReceived(event.getMessage());
                        break;
                    case PEER_DISCOVERED:
                        listener.onPeerDiscovered(event.getPeer());
                        break;
                    case PEER_LOST:
                        listener.onPeerLost(event.getPeer());
                        break;
                }
            } catch (Exception e) {
                logError("Error notifying listener", e);
            }
        }
    }
    
    
    // ============ METRICS ============
    
    /**
     * Initializes the metrics map with default values.
     */
    private void initializeMetrics() {
        setMetric("messages.sent", 0);
        setMetric("messages.received", 0);
        setMetric("messages.send.failed", 0);
        setMetric("messages.send.error", 0);
        setMetric("peers.total", 0);
        setMetric("peers.active", 0);
        setMetric("errors.count", 0);
        setMetric("uptime.seconds", 0);
    }
    
    /**
     * Increments a metric by 1.
     * 
     * @param name The name of the metric
     */
    protected void incrementMetric(String name) {
        metrics.computeIfAbsent(name, k -> new AtomicLong(0)).incrementAndGet();
    }
    
    /**
     * Sets a metric to a specific value.
     * 
     * @param name The name of the metric
     * @param value The value to set
     */
    protected void setMetric(String name, long value) {
        metrics.computeIfAbsent(name, k -> new AtomicLong(0)).set(value);
    }
    
    /**
     * Gets the current value of a metric.
     * 
     * @param name The name of the metric
     * @return The metric value, or 0 if not found
     */
    public long getMetric(String name) {
        AtomicLong metric = metrics.get(name);
        return metric != null ? metric.get() : 0L;
    }
    
    /**
     * Gets all metrics as a map.
     * 
     * @return Map of metric names to values
     */
    public Map<String, Long> getAllMetrics() {
        Map<String, Long> result = new HashMap<>();
        for (Map.Entry<String, AtomicLong> entry : metrics.entrySet()) {
            result.put(entry.getKey(), entry.getValue().get());
        }
        
        // Add uptime
        long uptime = (System.currentTimeMillis() - startTime) / 1000;
        result.put("uptime.seconds", uptime);
        
        return result;
    }
    
    
    // ============ UTILITY METHODS ============
    
    /**
     * Generates a unique node ID.
     * Format: "node_" + 12 character hex string
     * 
     * @return A unique node ID
     */
    private String generateNodeId() {
        return "node_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }
    
    /**
     * Initializes capabilities based on node type.
     * 
     * @return The appropriate NodeCapabilities object
     */
    private NodeCapabilities initializeCapabilities() {
        switch (nodeType) {
            case FULL_NODE:
                return NodeCapabilities.createFullNode();
            case MIX_NODE:
                return NodeCapabilities.createMixNode();
            case ENTRY_NODE:
                NodeCapabilities entryCaps = NodeCapabilities.createClientNode();
                entryCaps.setCanActAsEntry(true);
                return entryCaps;
            case EXIT_NODE:
                NodeCapabilities exitCaps = NodeCapabilities.createClientNode();
                exitCaps.setCanActAsExit(true);
                return exitCaps;
            case VALIDATOR_NODE:
                NodeCapabilities validatorCaps = NodeCapabilities.createClientNode();
                validatorCaps.setCanGeneratePoH(true);
                validatorCaps.setHasStorage(true);
                return validatorCaps;
            case LIGHT_NODE:
            default:
                return NodeCapabilities.createClientNode();
        }
    }
    
    /**
     * Gets the maximum number of connections allowed.
     * 
     * @return The maximum connections
     */
    private int getMaxConnections() {
        return config.getInt("max.connections", DEFAULT_MAX_CONNECTIONS);
    }
    
    /**
     * Checks if the node is running.
     * 
     * @return true if the node is running
     */
    protected boolean isRunning() {
        return running.get() && status == NodeStatus.RUNNING;
    }
    
    
    // ============ LOGGING METHODS ============
    
    /**
     * Logs an info message.
     * 
     * @param message The message to log
     */
    protected void logInfo(String message) {
        System.out.println("[INFO] [" + nodeId + "] " + message);
    }
    
    /**
     * Logs a debug message (only if debug mode is enabled).
     * 
     * @param message The message to log
     */
    protected void logDebug(String message) {
        if (config.getBoolean("debug", false)) {
            System.out.println("[DEBUG] [" + nodeId + "] " + message);
        }
    }
    
    /**
     * Logs a warning message.
     * 
     * @param message The message to log
     */
    protected void logWarning(String message) {
        System.out.println("[WARNING] [" + nodeId + "] " + message);
    }
    
    /**
     * Logs an error message with exception details.
     * 
     * @param message The error message
     * @param e The exception that occurred
     */
    protected void logError(String message, Exception e) {
        System.err.println("[ERROR] [" + nodeId + "] " + message + ": " + e.getMessage());
        incrementMetric("errors.count");
    }
    
    
    // ============ OBJECT METHODS ============
    
    @Override
    public String toString() {
        return String.format("AbstractNode{id='%s', type=%s, status=%s, load=%d, peers=%d}", 
            nodeId, nodeType, status, capabilities.getCurrentLoad(), peers.size());
    }
    
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        AbstractNode that = (AbstractNode) o;
        return Objects.equals(nodeId, that.nodeId);
    }
    
    @Override
    public int hashCode() {
        return Objects.hash(nodeId);
    }
}