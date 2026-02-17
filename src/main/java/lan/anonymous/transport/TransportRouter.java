package lan.anonymous.transport;

import lan.anonymous.core.Node;
import lan.anonymous.core.NodeCapabilities;
import lan.anonymous.peer.NetworkPeer;
import lan.anonymous.message.NodeMessage;
import lan.anonymous.config.Configuration;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

/**
 * TransportRouter handles the routing of messages through the anonymous network.
 * Implements onion routing with multiple hops, mixing, and random delays.
 */
public class TransportRouter {
    
    // ============ CONSTANTS ============
    
    /** Default buffer size for socket operations */
    private static final int BUFFER_SIZE = 65536;
    
    /** Maximum packet size in bytes */
    private static final int MAX_PACKET_SIZE = 65535;
    
    /** Protocol version */
    private static final byte PROTOCOL_VERSION = 0x01;
    
    
    // ============ FIELDS ============
    
    /** The local node */
    private final Node localNode;
    
    /** Configuration */
    private final Configuration config;
    
    /** Server socket for incoming connections */
    private ServerSocket serverSocket;
    
    /** Map of active connections */
    private final Map<String, TransportConnection> connections;
    
    /** Map of pending outgoing packets */
    private final Map<String, TransportPacket> pendingPackets;
    
    /** Queue for packets waiting to be mixed */
    private final BlockingQueue<TransportPacket> mixQueue;
    
    /** Queue for packets waiting to be sent */
    private final BlockingQueue<TransportPacket> sendQueue;
    
    /** Thread pools */
    private final ExecutorService connectionExecutor;
    private final ExecutorService mixExecutor;
    private final ScheduledExecutorService scheduler;
    
    /** Routing strategy */
    private final RoutingStrategy routingStrategy;
    
    /** Random number generator for delays */
    private final Random random;
    
    /** Running flag */
    private volatile boolean running;
    
    /** Statistics */
    private final AtomicLong packetsSent;
    private final AtomicLong packetsReceived;
    private final AtomicLong packetsMixed;
    private final AtomicLong packetsDropped;
    
    
    // ============ CONSTRUCTOR ============
    
    /**
     * Creates a new TransportRouter for the given node.
     * 
     * @param localNode The local node
     */
    public TransportRouter(Node localNode) {
        this.localNode = localNode;
        this.config = ((AbstractNode) localNode).getConfig(); // Cast might need adjustment
        this.connections = new ConcurrentHashMap<>();
        this.pendingPackets = new ConcurrentHashMap<>();
        this.mixQueue = new LinkedBlockingQueue<>();
        this.sendQueue = new LinkedBlockingQueue<>();
        
        // Thread pools
        int threadPoolSize = config.getThreadPoolSize();
        this.connectionExecutor = Executors.newFixedThreadPool(threadPoolSize);
        this.mixExecutor = Executors.newSingleThreadExecutor();
        this.scheduler = Executors.newScheduledThreadPool(config.getSchedulerPoolSize());
        
        // Strategy
        this.routingStrategy = new DefaultRoutingStrategy(config);
        this.random = new SecureRandom();
        
        // Statistics
        this.packetsSent = new AtomicLong(0);
        this.packetsReceived = new AtomicLong(0);
        this.packetsMixed = new AtomicLong(0);
        this.packetsDropped = new AtomicLong(0);
        
        this.running = false;
    }
    
    
    // ============ LIFECYCLE METHODS ============
    
    /**
     * Starts the transport router.
     * 
     * @throws IOException if server socket cannot be created
     */
    public void start() throws IOException {
        if (running) {
            return;
        }
        
        int port = config.getTransportPort();
        this.serverSocket = new ServerSocket(port);
        this.running = true;
        
        // Start accepting connections
        startConnectionAcceptor();
        
        // Start packet processors
        startMixProcessor();
        startSendProcessor();
        
        // Start cleanup task
        startCleanupTask();
        
        System.out.println("[TransportRouter] Started on port " + port);
    }
    
    /**
     * Stops the transport router.
     */
    public void stop() {
        if (!running) {
            return;
        }
        
        running = false;
        
        // Close server socket
        try {
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }
        } catch (IOException e) {
            // Ignore
        }
        
        // Close all connections
        for (TransportConnection conn : connections.values()) {
            conn.close();
        }
        connections.clear();
        
        // Shutdown thread pools
        connectionExecutor.shutdown();
        mixExecutor.shutdown();
        scheduler.shutdown();
        
        try {
            if (!connectionExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                connectionExecutor.shutdownNow();
            }
            if (!mixExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                mixExecutor.shutdownNow();
            }
            if (!scheduler.awaitTermination(5, TimeUnit.SECONDS)) {
                scheduler.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        
        System.out.println("[TransportRouter] Stopped");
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
                } catch (SocketException e) {
                    // Server socket closed, ignore
                    break;
                } catch (IOException e) {
                    if (running) {
                        System.err.println("[TransportRouter] Error accepting connection: " + e.getMessage());
                    }
                }
            }
        });
    }
    
    /**
     * Handles a new incoming connection.
     * 
     * @param socket The accepted socket
     */
    private void handleIncomingConnection(Socket socket) {
        connectionExecutor.submit(() -> {
            try {
                // Set socket options
                socket.setSoTimeout(config.getConnectionTimeoutMs());
                socket.setTcpNoDelay(true);
                
                // Create connection object
                TransportConnection conn = new TransportConnection(socket, true);
                
                // Perform handshake
                if (performHandshake(conn)) {
                    // Store connection
                    connections.put(conn.getRemotePeerId(), conn);
                    
                    // Start reader thread
                    startConnectionReader(conn);
                    
                    System.out.println("[TransportRouter] New connection from " + 
                        socket.getInetAddress().getHostAddress() + ":" + socket.getPort());
                } else {
                    socket.close();
                }
                
            } catch (IOException e) {
                System.err.println("[TransportRouter] Error handling connection: " + e.getMessage());
            }
        });
    }
    
    /**
     * Starts a reader thread for a connection.
     * 
     * @param conn The connection to read from
     */
    private void startConnectionReader(TransportConnection conn) {
        connectionExecutor.submit(() -> {
            try {
                DataInputStream dis = new DataInputStream(conn.getSocket().getInputStream());
                
                while (running && conn.isOpen()) {
                    // Read packet header
                    int length = dis.readInt();
                    if (length <= 0 || length > MAX_PACKET_SIZE) {
                        System.err.println("[TransportRouter] Invalid packet length: " + length);
                        break;
                    }
                    
                    // Read packet data
                    byte[] data = new byte[length];
                    dis.readFully(data);
                    
                    // Deserialize packet
                    TransportPacket packet = TransportPacket.fromBytes(data);
                    
                    // Process received packet
                    processReceivedPacket(packet, conn);
                }
                
            } catch (EOFException e) {
                // Connection closed normally
            } catch (SocketTimeoutException e) {
                // Timeout, check if we should keep connection
                if (running && conn.isOpen()) {
                    // Send keepalive
                    sendKeepAlive(conn);
                }
            } catch (IOException e) {
                if (running) {
                    System.err.println("[TransportRouter] Error reading from connection: " + e.getMessage());
                }
            } finally {
                // Remove and close connection
                connections.remove(conn.getRemotePeerId());
                conn.close();
            }
        });
    }
    
    /**
     * Performs handshake with a remote peer.
     * 
     * @param conn The connection
     * @return true if handshake successful
     */
    private boolean performHandshake(TransportConnection conn) {
        try {
            DataOutputStream dos = new DataOutputStream(conn.getSocket().getOutputStream());
            DataInputStream dis = new DataInputStream(conn.getSocket().getInputStream());
            
            if (conn.isIncoming()) {
                // Incoming connection: receive handshake first
                String remotePeerId = dis.readUTF();
                int capabilitiesLength = dis.readInt();
                byte[] capabilitiesData = new byte[capabilitiesLength];
                dis.readFully(capabilitiesData);
                
                conn.setRemotePeerId(remotePeerId);
                conn.setRemoteCapabilities(NodeCapabilities.fromBytes(capabilitiesData));
                
                // Send our handshake
                dos.writeUTF(localNode.getNodeId());
                byte[] localCapsData = localNode.getCapabilities().toBytes();
                dos.writeInt(localCapsData.length);
                dos.write(localCapsData);
                dos.flush();
                
            } else {
                // Outgoing connection: send handshake first
                dos.writeUTF(localNode.getNodeId());
                byte[] localCapsData = localNode.getCapabilities().toBytes();
                dos.writeInt(localCapsData.length);
                dos.write(localCapsData);
                dos.flush();
                
                // Receive response
                String remotePeerId = dis.readUTF();
                int capabilitiesLength = dis.readInt();
                byte[] capabilitiesData = new byte[capabilitiesLength];
                dis.readFully(capabilitiesData);
                
                conn.setRemotePeerId(remotePeerId);
                conn.setRemoteCapabilities(NodeCapabilities.fromBytes(capabilitiesData));
            }
            
            return true;
            
        } catch (Exception e) {
            System.err.println("[TransportRouter] Handshake failed: " + e.getMessage());
            return false;
        }
    }
    
    /**
     * Sends a keepalive message on a connection.
     * 
     * @param conn The connection
     */
    private void sendKeepAlive(TransportConnection conn) {
        try {
            TransportPacket keepalive = TransportPacket.createKeepAlive(localNode.getNodeId());
            sendPacket(keepalive, conn);
        } catch (Exception e) {
            // Ignore, connection will be closed
        }
    }
    
    
    // ============ PACKET PROCESSING ============
    
    /**
     * Starts the mix processor thread.
     */
    private void startMixProcessor() {
        mixExecutor.submit(() -> {
            List<TransportPacket> batch = new ArrayList<>();
            int batchSize = config.getMixBatchSize();
            
            while (running) {
                try {
                    // Collect packets for mixing
                    TransportPacket packet = mixQueue.poll(1, TimeUnit.SECONDS);
                    if (packet != null) {
                        batch.add(packet);
                    }
                    
                    // Process batch when ready
                    if (batch.size() >= batchSize || 
                        (batch.size() > 0 && mixQueue.isEmpty())) {
                        processMixBatch(batch);
                        batch.clear();
                    }
                    
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
            
            // Process remaining packets
            if (!batch.isEmpty()) {
                processMixBatch(batch);
            }
        });
    }
    
    /**
     * Processes a batch of packets for mixing.
     * 
     * @param batch The batch to process
     */
    private void processMixBatch(List<TransportPacket> batch) {
        // Shuffle the batch for anonymity
        Collections.shuffle(batch, random);
        
        for (TransportPacket packet : batch) {
            try {
                // Apply random delay
                int delay = routingStrategy.calculateDelay(packet.getCurrentHop());
                Thread.sleep(delay);
                
                // Process the packet
                if (packet.isAtFinalHop()) {
                    // This is the exit node, deliver to recipient
                    deliverPacket(packet);
                } else {
                    // Forward to next hop
                    forwardPacket(packet);
                }
                
                packetsMixed.incrementAndGet();
                
            } catch (Exception e) {
                System.err.println("[TransportRouter] Error processing mixed packet: " + e.getMessage());
                packetsDropped.incrementAndGet();
            }
        }
    }
    
    /**
     * Starts the send processor thread.
     */
    private void startSendProcessor() {
        connectionExecutor.submit(() -> {
            while (running) {
                try {
                    TransportPacket packet = sendQueue.take();
                    sendPacketNow(packet);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        });
    }
    
    /**
     * Sends a packet immediately (called by send processor).
     * 
     * @param packet The packet to send
     */
    private void sendPacketNow(TransportPacket packet) {
        try {
            // Get next hop
            RouteHop nextHop = packet.getNextHop();
            
            // Get or create connection
            TransportConnection conn = getConnection(nextHop);
            if (conn == null) {
                System.err.println("[TransportRouter] Cannot send packet: no connection to " + nextHop.getAddress());
                packetsDropped.incrementAndGet();
                return;
            }
            
            // Send the packet
            sendPacket(packet, conn);
            
        } catch (Exception e) {
            System.err.println("[TransportRouter] Error sending packet: " + e.getMessage());
            packetsDropped.incrementAndGet();
        }
    }
    
    /**
     * Gets or creates a connection to a peer.
     * 
     * @param hop The route hop
     * @return The connection, or null if failed
     */
    private TransportConnection getConnection(RouteHop hop) {
        // Check if we already have a connection
        String peerId = hop.getPeerId();
        TransportConnection conn = connections.get(peerId);
        
        if (conn != null && conn.isOpen()) {
            return conn;
        }
        
        // Create new connection
        try {
            Socket socket = new Socket(hop.getAddress(), hop.getPort());
            socket.setSoTimeout(config.getConnectionTimeoutMs());
            socket.setTcpNoDelay(true);
            
            conn = new TransportConnection(socket, false);
            
            if (performHandshake(conn)) {
                connections.put(peerId, conn);
                startConnectionReader(conn);
                return conn;
            } else {
                socket.close();
                return null;
            }
            
        } catch (IOException e) {
            System.err.println("[TransportRouter] Failed to connect to " + hop.getAddress() + ": " + e.getMessage());
            return null;
        }
    }
    
    /**
     * Sends a packet over a connection.
     * 
     * @param packet The packet to send
     * @param conn The connection
     * @throws IOException if send fails
     */
    private void sendPacket(TransportPacket packet, TransportConnection conn) throws IOException {
        byte[] data = packet.toBytes();
        
        synchronized (conn) {
            DataOutputStream dos = new DataOutputStream(conn.getSocket().getOutputStream());
            dos.writeInt(data.length);
            dos.write(data);
            dos.flush();
        }
        
        packetsSent.incrementAndGet();
    }
    
    
    // ============ PACKET ROUTING ============
    
    /**
     * Sends a message through the anonymous network.
     * 
     * @param message The message to send
     * @param recipient The recipient peer
     * @return true if message was queued for sending
     */
    public boolean sendMessage(NodeMessage message, NetworkPeer recipient) {
        try {
            // Create route
            Route route = routingStrategy.createRoute(
                localNode,
                recipient,
                config.getMinHops(),
                config.getMaxHops()
            );
            
            // Create packet with onion encryption
            TransportPacket packet = TransportPacket.createMessage(
                message,
                route,
                localNode.getNodeId()
            );
            
            // Store for potential retransmission
            pendingPackets.put(packet.getPacketId(), packet);
            
            // Queue for sending
            sendQueue.offer(packet);
            
            // Schedule cleanup
            schedulePacketCleanup(packet);
            
            return true;
            
        } catch (Exception e) {
            System.err.println("[TransportRouter] Error creating message packet: " + e.getMessage());
            return false;
        }
    }
    
    /**
     * Processes a received packet.
     * 
     * @param packet The received packet
     * @param conn The connection it came from
     */
    private void processReceivedPacket(TransportPacket packet, TransportConnection conn) {
        packetsReceived.incrementAndGet();
        
        // Check packet type
        switch (packet.getType()) {
            case MESSAGE:
                handleMessagePacket(packet, conn);
                break;
                
            case KEEPALIVE:
                // Just update stats
                break;
                
            case ROUTE_TEST:
                handleRouteTestPacket(packet, conn);
                break;
                
            case CONTROL:
                handleControlPacket(packet, conn);
                break;
        }
    }
    
    /**
     * Handles a message packet.
     * 
     * @param packet The packet
     * @param conn The connection
     */
    private void handleMessagePacket(TransportPacket packet, TransportConnection conn) {
        try {
            // Check if this is the final destination
            if (packet.isForNode(localNode.getNodeId())) {
                // Decrypt the final layer
                NodeMessage message = packet.extractMessage(localNode);
                
                // Deliver to local node
                deliverToLocalNode(message);
                
            } else {
                // Queue for mixing
                mixQueue.offer(packet);
            }
            
        } catch (Exception e) {
            System.err.println("[TransportRouter] Error handling message packet: " + e.getMessage());
            packetsDropped.incrementAndGet();
        }
    }
    
    /**
     * Handles a route test packet.
     * 
     * @param packet The packet
     * @param conn The connection
     */
    private void handleRouteTestPacket(TransportPacket packet, TransportConnection conn) {
        try {
            // Echo back for latency measurement
            if (!packet.isForNode(localNode.getNodeId())) {
                // Forward as is
                mixQueue.offer(packet);
            } else {
                // Send response
                TransportPacket response = TransportPacket.createRouteTestResponse(
                    packet.getPacketId(),
                    localNode.getNodeId()
                );
                sendPacket(response, conn);
            }
            
        } catch (Exception e) {
            System.err.println("[TransportRouter] Error handling route test: " + e.getMessage());
        }
    }
    
    /**
     * Handles a control packet.
     * 
     * @param packet The packet
     * @param conn The connection
     */
    private void handleControlPacket(TransportPacket packet, TransportConnection conn) {
        // Handle control messages (routing updates, etc.)
        // Implementation depends on protocol
    }
    
    /**
     * Forwards a packet to the next hop.
     * 
     * @param packet The packet to forward
     * @throws Exception if forwarding fails
     */
    private void forwardPacket(TransportPacket packet) throws Exception {
        // Remove one layer of encryption
        packet.peelLayer();
        
        // Get next hop
        RouteHop nextHop = packet.getNextHop();
        if (nextHop == null) {
            throw new Exception("No next hop available");
        }
        
        // Queue for sending
        sendQueue.offer(packet);
    }
    
    /**
     * Delivers a packet to the final recipient.
     * 
     * @param packet The packet
     * @throws Exception if delivery fails
     */
    private void deliverPacket(TransportPacket packet) throws Exception {
        // Extract the final message
        NodeMessage message = packet.extractFinalMessage();
        
        // Deliver to local node
        deliverToLocalNode(message);
    }
    
    /**
     * Delivers a message to the local node.
     * 
     * @param message The message
     */
    private void deliverToLocalNode(NodeMessage message) {
        // Find the peer that sent this
        NetworkPeer sender = findPeerById(message.getSenderId());
        if (sender != null) {
            // Notify local node
            ((AbstractNode) localNode).onMessageReceived(message, sender);
        }
    }
    
    
    // ============ UTILITY METHODS ============
    
    /**
     * Finds a peer by its ID.
     * 
     * @param peerId The peer ID
     * @return The peer, or null if not found
     */
    private NetworkPeer findPeerById(String peerId) {
        return localNode.getPeer(peerId);
    }
    
    /**
     * Schedules cleanup for a pending packet.
     * 
     * @param packet The packet
     */
    private void schedulePacketCleanup(TransportPacket packet) {
        scheduler.schedule(() -> {
            pendingPackets.remove(packet.getPacketId());
        }, 30, TimeUnit.SECONDS);
    }
    
    /**
     * Starts the cleanup task for stale connections.
     */
    private void startCleanupTask() {
        scheduler.scheduleAtFixedRate(() -> {
            cleanupStaleConnections();
        }, 60, 60, TimeUnit.SECONDS);
    }
    
    /**
     * Cleans up stale connections.
     */
    private void cleanupStaleConnections() {
        long now = System.currentTimeMillis();
        long timeout = config.getConnectionTimeoutMs();
        
        Iterator<Map.Entry<String, TransportConnection>> it = connections.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, TransportConnection> entry = it.next();
            TransportConnection conn = entry.getValue();
            
            if (!conn.isOpen() || (now - conn.getLastActivity()) > timeout) {
                conn.close();
                it.remove();
            }
        }
    }
    
    
    // ============ STATISTICS ============
    
    /**
     * Gets the number of packets sent.
     */
    public long getPacketsSent() {
        return packetsSent.get();
    }
    
    /**
     * Gets the number of packets received.
     */
    public long getPacketsReceived() {
        return packetsReceived.get();
    }
    
    /**
     * Gets the number of packets mixed.
     */
    public long getPacketsMixed() {
        return packetsMixed.get();
    }
    
    /**
     * Gets the number of packets dropped.
     */
    public long getPacketsDropped() {
        return packetsDropped.get();
    }
    
    /**
     * Gets the number of active connections.
     */
    public int getActiveConnectionCount() {
        return connections.size();
    }
    
    /**
     * Gets the size of the mix queue.
     */
    public int getMixQueueSize() {
        return mixQueue.size();
    }
    
    /**
     * Gets the size of the send queue.
     */
    public int getSendQueueSize() {
        return sendQueue.size();
    }
    
    
    // ============ INNER CLASSES ============
    
    /**
     * Represents a connection to a remote peer.
     */
    public static class TransportConnection {
        private final Socket socket;
        private final boolean incoming;
        private String remotePeerId;
        private NodeCapabilities remoteCapabilities;
        private long lastActivity;
        private volatile boolean open;
        
        public TransportConnection(Socket socket, boolean incoming) {
            this.socket = socket;
            this.incoming = incoming;
            this.lastActivity = System.currentTimeMillis();
            this.open = true;
        }
        
        public Socket getSocket() { return socket; }
        public boolean isIncoming() { return incoming; }
        public String getRemotePeerId() { return remotePeerId; }
        public void setRemotePeerId(String id) { this.remotePeerId = id; }
        
        public NodeCapabilities getRemoteCapabilities() { return remoteCapabilities; }
        public void setRemoteCapabilities(NodeCapabilities caps) { this.remoteCapabilities = caps; }
        
        public long getLastActivity() { return lastActivity; }
        public void updateActivity() { this.lastActivity = System.currentTimeMillis(); }
        
        public boolean isOpen() { 
            return open && socket != null && !socket.isClosed(); 
        }
        
        public void close() {
            open = false;
            try {
                if (socket != null && !socket.isClosed()) {
                    socket.close();
                }
            } catch (IOException e) {
                // Ignore
            }
        }
    }
}