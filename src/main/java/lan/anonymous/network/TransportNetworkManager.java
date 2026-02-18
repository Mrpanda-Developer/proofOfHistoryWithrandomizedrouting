package lan.anonymous.network;

import lan.anonymous.core.Node;
import lan.anonymous.core.NodeCapabilities;
import lan.anonymous.identity.IdentityManager;
import lan.anonymous.peer.NetworkPeer;
import lan.anonymous.transport.TransportRouter;
import lan.anonymous.transport.Route;
import lan.anonymous.transport.TransportPacket;
import lan.anonymous.message.PrivateMessage;
import lan.anonymous.message.MessageHandler;
import lan.anonymous.poh.PoHRecorder;
import lan.anonymous.config.Configuration;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * TransportNetworkManager is the central coordinator for all network transport operations.
 * It manages:
 * - The transport router for anonymous message routing
 * - Peer connections and discovery
 * - Load balancing across available nodes
 * - Message handling and delivery
 * - Integration with Proof of History
 * 
 * This class acts as the bridge between the application layer and the transport layer.
 */
public class TransportNetworkManager {
    
    // ============ CONSTANTS ============
    
    /** Default transport port */
    public static final int DEFAULT_TRANSPORT_PORT = 8889;
    
    /** Default discovery port */
    public static final int DEFAULT_DISCOVERY_PORT = 8888;
    
    /** Maximum packet size */
    private static final int MAX_PACKET_SIZE = 65535;
    
    /** Connection timeout in milliseconds */
    private static final int CONNECTION_TIMEOUT = 30000;
    
    
    // ============ FIELDS ============
    
    /** The local node */
    private final Node localNode;
    
    /** Identity manager */
    private final IdentityManager identityManager;
    
    /** Configuration */
    private final Configuration config;
    
    /** Transport router for anonymous routing */
    private TransportRouter transportRouter;
    
    /** Connection pool for managing sockets */
    private ConnectionPool connectionPool;
    
    /** Load balancer for distributing traffic */
    private LoadBalancer loadBalancer;
    
    /** Message handler for processing messages */
    private MessageHandler messageHandler;
    
    /** PoH recorder for network events */
    private PoHRecorder pohRecorder;
    
    /** Map of known peers (peerId -> NetworkPeer) */
    private final Map<String, NetworkPeer> peers;
    
    /** Map of peer addresses for quick lookup */
    private final Map<InetAddress, NetworkPeer> peersByAddress;
    
    /** Map of active routes (routeId -> Route) */
    private final Map<String, Route> activeRoutes;
    
    /** Server socket for incoming connections */
    private ServerSocket serverSocket;
    
    /** Thread pools */
    private final ExecutorService connectionExecutor;
    private final ScheduledExecutorService scheduler;
    
    /** Running flag */
    private volatile boolean running;
    
    /** Lock for thread safety */
    private final Object lock;
    
    
    // ============ CONSTRUCTOR ============
    
    /**
     * Creates a new TransportNetworkManager for the specified node.
     * 
     * @param localNode The local node
     * @param identityManager The identity manager
     * @param config The configuration
     */
    public TransportNetworkManager(Node localNode, IdentityManager identityManager, 
                                  Configuration config) {
        this.localNode = localNode;
        this.identityManager = identityManager;
        this.config = config;
        
        this.peers = new ConcurrentHashMap<>();
        this.peersByAddress = new ConcurrentHashMap<>();
        this.activeRoutes = new ConcurrentHashMap<>();
        
        int threadPoolSize = config.getInt("thread.pool.size", 10);
        this.connectionExecutor = Executors.newFixedThreadPool(threadPoolSize);
        this.scheduler = Executors.newScheduledThreadPool(3);
        
        this.lock = new Object();
        this.running = false;
    }
    
    
    // ============ INITIALIZATION ============
    
    /**
     * Initializes all components of the transport network.
     * 
     * @throws IOException if server socket cannot be created
     */
    private void initializeComponents() throws IOException {
        // Create connection pool
        int maxConnections = config.getInt("transport.max.connections", 50);
        this.connectionPool = new ConnectionPool(maxConnections);
        
        // Create load balancer
        this.loadBalancer = new LoadBalancer();
        
        // Create transport router
        this.transportRouter = new TransportRouter(localNode, this);
        
        // Create message handler
        this.messageHandler = new MessageHandler(localNode, identityManager);
        
        // Create server socket
        int port = config.getInt("network.transport.port", DEFAULT_TRANSPORT_PORT);
        this.serverSocket = new ServerSocket(port);
        this.serverSocket.setSoTimeout(1000);
        
        System.out.println("[TransportNetworkManager] Initialized on port " + port);
    }
    
    /**
     * Sets the PoH recorder for this network manager.
     * 
     * @param recorder The PoH recorder
     */
    public void setPoHRecorder(PoHRecorder recorder) {
        this.pohRecorder = recorder;
        if (transportRouter != null) {
            transportRouter.setPoHRecorder(recorder);
        }
    }
    
    
    // ============ LIFECYCLE METHODS ============
    
    /**
     * Starts the transport network manager.
     * 
     * @throws IOException if initialization fails
     */
    public void start() throws IOException {
        synchronized (lock) {
            if (running) {
                return;
            }
            
            initializeComponents();
            running = true;
        }
        
        // Start transport router
        if (transportRouter != null) {
            transportRouter.start();
        }
        
        // Start connection acceptor
        startConnectionAcceptor();
        
        // Start cleanup task
        startCleanupTask();
        
        System.out.println("[TransportNetworkManager] Started");
    }
    
    /**
     * Stops the transport network manager and cleans up resources.
     */
    public void stop() {
        synchronized (lock) {
            if (!running) {
                return;
            }
            running = false;
        }
        
        // Stop transport router
        if (transportRouter != null) {
            transportRouter.stop();
        }
        
        // Close server socket
        if (serverSocket != null && !serverSocket.isClosed()) {
            try {
                serverSocket.close();
            } catch (IOException e) {
                // Ignore
            }
        }
        
        // Close all connections
        if (connectionPool != null) {
            connectionPool.closeAll();
        }
        
        // Shutdown executors
        connectionExecutor.shutdown();
        scheduler.shutdown();
        
        try {
            if (!connectionExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                connectionExecutor.shutdownNow();
            }
            if (!scheduler.awaitTermination(5, TimeUnit.SECONDS)) {
                scheduler.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        
        // Clear maps
        peers.clear();
        peersByAddress.clear();
        activeRoutes.clear();
        
        System.out.println("[TransportNetworkManager] Stopped");
    }
    
    
    // ============ CONNECTION MANAGEMENT ============
    
    /**
     * Starts the thread that accepts incoming connections.
     */
    private void startConnectionAcceptor() {
        connectionExecutor.submit(() -> {
            while (running) {
                try {
                    Socket clientSocket = serverSocket.accept();
                    handleIncomingConnection(clientSocket);
                } catch (SocketTimeoutException e) {
                    // Timeout, continue
                } catch (IOException e) {
                    if (running) {
                        System.err.println("[TransportNetworkManager] Error accepting connection: " + 
                                         e.getMessage());
                    }
                }
            }
        });
    }
    
    /**
     * Handles an incoming connection from a peer.
     * 
     * @param socket The accepted socket
     */
    private void handleIncomingConnection(Socket socket) {
        connectionExecutor.submit(() -> {
            try {
                socket.setSoTimeout(CONNECTION_TIMEOUT);
                socket.setTcpNoDelay(true);
                
                // Perform handshake to identify peer
                NetworkPeer peer = performHandshake(socket);
                
                if (peer != null) {
                    // Add to peer list
                    addPeer(peer);
                    
                    // Handle incoming messages on this connection
                    handlePeerMessages(socket, peer);
                } else {
                    socket.close();
                }
                
            } catch (Exception e) {
                System.err.println("[TransportNetworkManager] Error handling connection: " + 
                                 e.getMessage());
                try {
                    socket.close();
                } catch (IOException ex) {
                    // Ignore
                }
            }
        });
    }
    
    /**
     * Performs a handshake with a remote peer to establish identity.
     * 
     * @param socket The socket connected to the peer
     * @return The NetworkPeer object, or null if handshake fails
     * @throws Exception if handshake fails
     */
    private NetworkPeer performHandshake(Socket socket) throws Exception {
        DataInputStream dis = new DataInputStream(socket.getInputStream());
        DataOutputStream dos = new DataOutputStream(socket.getOutputStream());
        
        // Receive peer's handshake
        int handshakeLength = dis.readInt();
        byte[] handshakeData = new byte[handshakeLength];
        dis.readFully(handshakeData);
        
        String handshake = new String(handshakeData);
        String[] parts = handshake.split("\\|", 4);
        
        if (parts.length != 4 || !"HELLO".equals(parts[0])) {
            return null;
        }
        
        String peerId = parts[1];
        String anonymousId = parts[2];
        String displayName = parts[3];
        
        // Send our handshake
        String ourHandshake = String.format("HELLO|%s|%s|%s",
            localNode.getNodeId(),
            identityManager.getAnonymousId(),
            identityManager.getLocalUsername()
        );
        
        byte[] ourHandshakeData = ourHandshake.getBytes();
        dos.writeInt(ourHandshakeData.length);
        dos.write(ourHandshakeData);
        dos.flush();
        
        // Create peer object
        return new NetworkPeer(
            peerId,
            anonymousId,
            displayName,
            socket.getInetAddress(),
            socket.getPort()
        );
    }
    
    /**
     * Handles incoming messages from a connected peer.
     * 
     * @param socket The socket
     * @param peer The peer
     */
    private void handlePeerMessages(Socket socket, NetworkPeer peer) {
        try {
            DataInputStream dis = new DataInputStream(socket.getInputStream());
            
            while (running && !socket.isClosed()) {
                // Read message
                int length = dis.readInt();
                if (length <= 0 || length > MAX_PACKET_SIZE) {
                    break;
                }
                
                byte[] data = new byte[length];
                dis.readFully(data);
                
                // Check if this is a transport packet or direct message
                if (isTransportPacket(data)) {
                    TransportPacket packet = TransportPacket.fromBytes(data);
                    transportRouter.receivePacket(packet, peer);
                } else {
                    PrivateMessage message = PrivateMessage.fromBytes(data);
                    messageHandler.handleIncomingMessage(message, peer);
                }
                
                // Update peer last seen
                peer.updateLastSeen();
                
                // Record in PoH if available
                if (pohRecorder != null) {
                    pohRecorder.recordPeerConnected(peer.getAnonymousId(), "incoming");
                }
            }
            
        } catch (EOFException e) {
            // Connection closed normally
        } catch (Exception e) {
            if (running) {
                System.err.println("[TransportNetworkManager] Error reading from peer: " + 
                                 e.getMessage());
            }
        } finally {
            // Remove peer if connection lost
            removePeer(peer.getPeerId());
            connectionPool.removeConnection(peer.getPeerId());
            
            try {
                socket.close();
            } catch (IOException e) {
                // Ignore
            }
        }
    }
    
    /**
     * Determines if data is a transport packet or a direct message.
     * 
     * @param data The data to check
     * @return true if it's a transport packet
     */
    private boolean isTransportPacket(byte[] data) {
        // Check first byte for packet type identifier
        // Transport packets start with 0x01, messages with 0x02
        return data.length > 0 && data[0] == 0x01;
    }
    
    
    // ============ PEER MANAGEMENT ============
    
    /**
     * Adds a peer to the known peers list.
     * 
     * @param peer The peer to add
     */
    public void addPeer(NetworkPeer peer) {
        if (peer == null) {
            return;
        }
        
        peers.put(peer.getPeerId(), peer);
        peersByAddress.put(peer.getAddress(), peer);
        
        // Update load balancer
        if (loadBalancer != null) {
            loadBalancer.addPeer(peer);
        }
        
        System.out.println("[TransportNetworkManager] Peer added: " + peer.getDisplayName() +
                          " (" + peer.getAnonymousId() + ")");
    }
    
    /**
     * Removes a peer from the known peers list.
     * 
     * @param peerId The peer ID to remove
     */
    public void removePeer(String peerId) {
        NetworkPeer peer = peers.remove(peerId);
        if (peer != null) {
            peersByAddress.remove(peer.getAddress());
            
            // Update load balancer
            if (loadBalancer != null) {
                loadBalancer.removePeer(peerId);
            }
            
            // Remove from connection pool
            connectionPool.removeConnection(peerId);
            
            System.out.println("[TransportNetworkManager] Peer removed: " + 
                             peer.getDisplayName());
        }
    }
    
    /**
     * Gets a peer by its ID.
     * 
     * @param peerId The peer ID
     * @return The peer, or null if not found
     */
    public NetworkPeer getPeer(String peerId) {
        return peers.get(peerId);
    }
    
    /**
     * Gets a peer by its anonymous ID.
     * 
     * @param anonymousId The anonymous ID
     * @return The peer, or null if not found
     */
    public NetworkPeer getPeerByAnonymousId(String anonymousId) {
        for (NetworkPeer peer : peers.values()) {
            if (peer.getAnonymousId().equals(anonymousId)) {
                return peer;
            }
        }
        return null;
    }
    
    /**
     * Gets a peer by its address.
     * 
     * @param address The address
     * @return The peer, or null if not found
     */
    public NetworkPeer getPeerByAddress(InetAddress address) {
        return peersByAddress.get(address);
    }
    
    /**
     * Gets all known peers.
     * 
     * @return List of all peers
     */
    public List<NetworkPeer> getAllPeers() {
        return new ArrayList<>(peers.values());
    }
    
    /**
     * Gets active peers (seen within timeout).
     * 
     * @return List of active peers
     */
    public List<NetworkPeer> getActivePeers() {
        List<NetworkPeer> active = new ArrayList<>();
        long now = System.currentTimeMillis();
        long timeout = 60000; // 60 seconds
        
        for (NetworkPeer peer : peers.values()) {
            if ((now - peer.getLastSeen()) < timeout) {
                active.add(peer);
            }
        }
        
        return active;
    }
    
    
    // ============ MESSAGE SENDING ============
    
    /**
     * Sends a private message to a recipient through the anonymous network.
     * 
     * @param message The message to send
     * @param recipientId The recipient's anonymous ID
     * @return true if the message was sent successfully
     */
    public boolean sendPrivateMessage(PrivateMessage message, String recipientId) {
        NetworkPeer recipient = getPeerByAnonymousId(recipientId);
        if (recipient == null) {
            System.err.println("[TransportNetworkManager] Unknown recipient: " + recipientId);
            return false;
        }
        
        return sendPrivateMessage(message, recipient);
    }
    
    /**
     * Sends a private message to a recipient through the anonymous network.
     * 
     * @param message The message to send
     * @param recipient The recipient peer
     * @return true if the message was sent successfully
     */
    public boolean sendPrivateMessage(PrivateMessage message, NetworkPeer recipient) {
        try {
            // Use transport router for anonymous routing
            if (transportRouter != null) {
                return transportRouter.sendMessage(message, recipient);
            }
            
            // Fallback to direct connection
            return sendDirectMessage(message, recipient);
            
        } catch (Exception e) {
            System.err.println("[TransportNetworkManager] Failed to send message: " + 
                             e.getMessage());
            return false;
        }
    }
    
    /**
     * Sends a message directly to a peer (without routing).
     * 
     * @param message The message to send
     * @param recipient The recipient peer
     * @return true if successful
     */
    private boolean sendDirectMessage(PrivateMessage message, NetworkPeer recipient) {
        try {
            Socket socket = connectionPool.getConnection(
                recipient.getPeerId(),
                recipient.getAddress(),
                recipient.getTransportPort()
            );
            
            DataOutputStream dos = new DataOutputStream(socket.getOutputStream());
            byte[] data = message.toBytes();
            
            // Mark as message packet (0x02)
            byte[] packetData = new byte[data.length + 1];
            packetData[0] = 0x02;
            System.arraycopy(data, 0, packetData, 1, data.length);
            
            dos.writeInt(packetData.length);
            dos.write(packetData);
            dos.flush();
            
            // Update peer last seen
            recipient.updateLastSeen();
            
            // Record in PoH
            if (pohRecorder != null) {
                pohRecorder.recordMessageSent(
                    message.getMessageId(),
                    message.getSenderId(),
                    message.getRecipientId()
                );
            }
            
            return true;
            
        } catch (Exception e) {
            System.err.println("[TransportNetworkManager] Direct send failed: " + e.getMessage());
            return false;
        }
    }
    
    
    // ============ ROUTE MANAGEMENT ============
    
    /**
     * Creates a new anonymous route to a recipient.
     * 
     * @param recipientId The recipient's anonymous ID
     * @return The created route, or null if failed
     */
    public Route createRoute(String recipientId) {
        NetworkPeer recipient = getPeerByAnonymousId(recipientId);
        if (recipient == null) {
            return null;
        }
        
        return createRoute(recipient);
    }
    
    /**
     * Creates a new anonymous route to a recipient.
     * 
     * @param recipient The recipient peer
     * @return The created route, or null if failed
     */
    public Route createRoute(NetworkPeer recipient) {
        if (transportRouter == null) {
            return null;
        }
        
        Route route = transportRouter.createRoute(recipient);
        if (route != null) {
            activeRoutes.put(route.getRouteId(), route);
            
            // Schedule route cleanup
            scheduleRouteCleanup(route);
        }
        
        return route;
    }
    
    /**
     * Schedules cleanup for a route after it expires.
     * 
     * @param route The route to clean up
     */
    private void scheduleRouteCleanup(Route route) {
        scheduler.schedule(() -> {
            activeRoutes.remove(route.getRouteId());
        }, 30, TimeUnit.SECONDS); // Routes expire after 30 seconds
    }
    
    /**
     * Gets a route by its ID.
     * 
     * @param routeId The route ID
     * @return The route, or null if not found
     */
    public Route getRoute(String routeId) {
        return activeRoutes.get(routeId);
    }
    
    
    // ============ CLEANUP TASKS ============
    
    /**
     * Starts periodic cleanup of inactive peers and stale connections.
     */
    private void startCleanupTask() {
        scheduler.scheduleAtFixedRate(() -> {
            try {
                cleanupInactivePeers();
            } catch (Exception e) {
                System.err.println("[TransportNetworkManager] Cleanup error: " + e.getMessage());
            }
        }, 60, 60, TimeUnit.SECONDS);
    }
    
    /**
     * Removes peers that haven't been seen recently.
     */
    private void cleanupInactivePeers() {
        long now = System.currentTimeMillis();
        long timeout = 120000; // 2 minutes
        List<String> toRemove = new ArrayList<>();
        
        for (NetworkPeer peer : peers.values()) {
            if ((now - peer.getLastSeen()) > timeout) {
                toRemove.add(peer.getPeerId());
            }
        }
        
        for (String peerId : toRemove) {
            removePeer(peerId);
        }
    }
    
    
    // ============ STATISTICS ============
    
    /**
     * Gets the number of known peers.
     * 
     * @return Peer count
     */
    public int getPeerCount() {
        return peers.size();
    }
    
    /**
     * Gets the number of active peers.
     * 
     * @return Active peer count
     */
    public int getActivePeerCount() {
        return getActivePeers().size();
    }
    
    /**
     * Gets the number of active routes.
     * 
     * @return Route count
     */
    public int getRouteCount() {
        return activeRoutes.size();
    }
    
    /**
     * Gets network statistics.
     * 
     * @return Map of statistics
     */
    public Map<String, Object> getStatistics() {
        Map<String, Object> stats = new HashMap<>();
        
        stats.put("peers.total", getPeerCount());
        stats.put("peers.active", getActivePeerCount());
        stats.put("routes.active", getRouteCount());
        stats.put("connections.active", 
            connectionPool != null ? connectionPool.getActiveConnectionCount() : 0);
        stats.put("transport.packets.sent", 
            transportRouter != null ? transportRouter.getPacketsSent() : 0);
        stats.put("transport.packets.received", 
            transportRouter != null ? transportRouter.getPacketsReceived() : 0);
        
        if (loadBalancer != null) {
            stats.put("loadbalancer.peers", loadBalancer.getKnownPeerCount());
        }
        
        return stats;
    }
    
    
    // ============ GETTERS ============
    
    /**
     * Gets the transport router.
     * 
     * @return The transport router
     */
    public TransportRouter getTransportRouter() {
        return transportRouter;
    }
    
    /**
     * Gets the connection pool.
     * 
     * @return The connection pool
     */
    public ConnectionPool getConnectionPool() {
        return connectionPool;
    }
    
    /**
     * Gets the load balancer.
     * 
     * @return The load balancer
     */
    public LoadBalancer getLoadBalancer() {
        return loadBalancer;
    }
    
    /**
     * Gets the message handler.
     * 
     * @return The message handler
     */
    public MessageHandler getMessageHandler() {
        return messageHandler;
    }
    
    /**
     * Checks if the network manager is running.
     * 
     * @return true if running
     */
    public boolean isRunning() {
        return running;
    }
}