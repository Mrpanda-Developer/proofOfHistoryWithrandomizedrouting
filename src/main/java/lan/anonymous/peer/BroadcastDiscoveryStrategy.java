package lan.anonymous.peer;

import lan.anonymous.core.NodeCapabilities;
import lan.anonymous.core.NodeType;

import java.io.*;
import java.net.*;
import java.security.PublicKey;
import java.util.*;
import java.util.concurrent.*;

/**
 * BroadcastDiscoveryStrategy implements peer discovery using UDP broadcast.
 * It sends periodic broadcast messages to announce this node's presence
 * and listens for broadcasts from other nodes on the same local network.
 * 
 * Features:
 * - UDP broadcast for LAN discovery
 * - Periodic announcements
 * - Peer timeout detection
 * - Thread-safe operation
 * - Configurable ports and intervals
 */
public class BroadcastDiscoveryStrategy implements PeerDiscoveryStrategy {
    
    // ============ CONSTANTS ============
    
    /** Default broadcast address */
    private static final String DEFAULT_BROADCAST_ADDRESS = "255.255.255.255";
    
    /** Default discovery port */
    private static final int DEFAULT_DISCOVERY_PORT = 8888;
    
    /** Default discovery interval in milliseconds */
    private static final long DEFAULT_DISCOVERY_INTERVAL = 10000; // 10 seconds
    
    /** Buffer size for UDP packets */
    private static final int BUFFER_SIZE = 65536;
    
    /** Magic number for discovery packets */
    private static final byte[] MAGIC = {0x41, 0x4E, 0x4F, 0x4E}; // "ANON"
    
    /** Protocol version */
    private static final byte PROTOCOL_VERSION = 0x01;
    
    
    // ============ FIELDS ============
    
    /** Broadcast address */
    private final InetAddress broadcastAddress;
    
    /** Discovery port */
    private final int discoveryPort;
    
    /** Local peer information */
    private NetworkPeer localPeer;
    
    /** Local node capabilities */
    private NodeCapabilities localCapabilities;
    
    /** UDP socket for discovery */
    private DatagramSocket socket;
    
    /** Map of discovered peers (peerId -> peer) */
    private final Map<String, NetworkPeer> discoveredPeers;
    
    /** Map of peer IDs to last seen timestamps */
    private final Map<String, Long> lastSeen;
    
    /** List of discovery listeners */
    private final List<DiscoveryListener> listeners;
    
    /** Thread pools */
    private final ExecutorService executorService;
    private final ScheduledExecutorService scheduler;
    
    /** Discovery interval */
    private volatile long discoveryInterval;
    
    /** Running flag */
    private volatile boolean running;
    
    /** Lock for thread safety */
    private final Object lock;
    
    
    // ============ CONSTRUCTORS ============
    
    /**
     * Creates a new BroadcastDiscoveryStrategy with default settings.
     * 
     * @throws UnknownHostException if broadcast address cannot be resolved
     * @throws SocketException if socket cannot be created
     */
    public BroadcastDiscoveryStrategy() throws UnknownHostException, SocketException {
        this(DEFAULT_BROADCAST_ADDRESS, DEFAULT_DISCOVERY_PORT);
    }
    
    /**
     * Creates a new BroadcastDiscoveryStrategy with custom settings.
     * 
     * @param broadcastAddress The broadcast address to use
     * @param discoveryPort The port to use for discovery
     * @throws UnknownHostException if broadcast address cannot be resolved
     * @throws SocketException if socket cannot be created
     */
    public BroadcastDiscoveryStrategy(String broadcastAddress, int discoveryPort) 
            throws UnknownHostException, SocketException {
        this.broadcastAddress = InetAddress.getByName(broadcastAddress);
        this.discoveryPort = discoveryPort;
        this.discoveredPeers = new ConcurrentHashMap<>();
        this.lastSeen = new ConcurrentHashMap<>();
        this.listeners = new CopyOnWriteArrayList<>();
        this.executorService = Executors.newCachedThreadPool();
        this.scheduler = Executors.newScheduledThreadPool(2);
        this.discoveryInterval = DEFAULT_DISCOVERY_INTERVAL;
        this.lock = new Object();
        
        // Create socket
        this.socket = new DatagramSocket(discoveryPort);
        this.socket.setBroadcast(true);
        this.socket.setSoTimeout(1000);
    }
    
    
    // ============ INITIALIZATION ============
    
    /**
     * Sets the local peer information.
     * 
     * @param peer The local peer
     */
    public void setLocalPeer(NetworkPeer peer) {
        this.localPeer = peer;
    }
    
    /**
     * Sets the local node capabilities.
     * 
     * @param capabilities The local capabilities
     */
    public void setLocalCapabilities(NodeCapabilities capabilities) {
        this.localCapabilities = capabilities;
    }
    
    
    // ============ DISCOVERY STRATEGY IMPLEMENTATION ============
    
    @Override
    public void startDiscovery() {
        synchronized (lock) {
            if (running || localPeer == null) {
                return;
            }
            running = true;
        }
        
        // Start listener thread
        startListener();
        
        // Start announcer thread
        startAnnouncer();
        
        System.out.println("[BroadcastDiscovery] Started on " + broadcastAddress +
                          ":" + discoveryPort);
    }
    
    @Override
    public void stopDiscovery() {
        synchronized (lock) {
            if (!running) {
                return;
            }
            running = false;
        }
        
        // Shutdown executors
        executorService.shutdown();
        scheduler.shutdown();
        
        try {
            if (!executorService.awaitTermination(5, TimeUnit.SECONDS)) {
                executorService.shutdownNow();
            }
            if (!scheduler.awaitTermination(5, TimeUnit.SECONDS)) {
                scheduler.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        
        // Close socket
        if (socket != null && !socket.isClosed()) {
            socket.close();
        }
        
        // Clear discovered peers
        discoveredPeers.clear();
        lastSeen.clear();
        
        System.out.println("[BroadcastDiscovery] Stopped");
    }
    
    @Override
    public List<NetworkPeer> discoverPeers() {
        // Perform a single discovery cycle
        try {
            sendDiscoveryProbe();
            Thread.sleep(1000); // Wait for responses
            
            List<NetworkPeer> peers = new ArrayList<>(discoveredPeers.values());
            
            // Filter active peers
            long now = System.currentTimeMillis();
            peers.removeIf(p -> (now - lastSeen.getOrDefault(p.getPeerId(), 0L)) > 30000);
            
            return peers;
            
        } catch (Exception e) {
            notifyError(e);
            return new ArrayList<>();
        }
    }
    
    @Override
    public void announcePresence(NetworkPeer peer, NodeCapabilities capabilities) {
        this.localPeer = peer;
        this.localCapabilities = capabilities;
        
        try {
            sendAnnouncement();
        } catch (Exception e) {
            notifyError(e);
        }
    }
    
    @Override
    public NetworkPeer probePeer(InetAddress address, int port) {
        try {
            // Send probe to specific address
            sendProbeToAddress(address, port);
            
            // Wait for response
            Thread.sleep(500);
            
            // Check if we got a response
            for (NetworkPeer peer : discoveredPeers.values()) {
                if (peer.getAddress().equals(address)) {
                    return peer;
                }
            }
            
            return null;
            
        } catch (Exception e) {
            notifyError(e);
            return null;
        }
    }
    
    @Override
    public boolean isRunning() {
        return running;
    }
    
    @Override
    public long getDiscoveryInterval() {
        return discoveryInterval;
    }
    
    @Override
    public void setDiscoveryInterval(long intervalMs) {
        this.discoveryInterval = intervalMs;
    }
    
    @Override
    public void addDiscoveryListener(DiscoveryListener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }
    
    @Override
    public void removeDiscoveryListener(DiscoveryListener listener) {
        listeners.remove(listener);
    }
    
    
    // ============ BACKGROUND TASKS ============
    
    /**
     * Starts the UDP listener thread.
     */
    private void startListener() {
        executorService.submit(() -> {
            byte[] buffer = new byte[BUFFER_SIZE];
            
            while (running) {
                try {
                    DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                    socket.receive(packet);
                    
                    // Process received packet
                    processDiscoveryPacket(packet);
                    
                } catch (SocketTimeoutException e) {
                    // Timeout, continue
                } catch (IOException e) {
                    if (running) {
                        System.err.println("[BroadcastDiscovery] Listener error: " + e.getMessage());
                        notifyError(e);
                    }
                }
            }
        });
    }
    
    /**
     * Starts the periodic announcer thread.
     */
    private void startAnnouncer() {
        scheduler.scheduleAtFixedRate(() -> {
            try {
                sendAnnouncement();
            } catch (Exception e) {
                System.err.println("[BroadcastDiscovery] Announce error: " + e.getMessage());
                notifyError(e);
            }
        }, 0, discoveryInterval, TimeUnit.MILLISECONDS);
    }
    
    /**
     * Sends a discovery probe to find peers.
     * 
     * @throws IOException if send fails
     */
    private void sendDiscoveryProbe() throws IOException {
        if (localPeer == null) {
            return;
        }
        
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream dos = new DataOutputStream(baos);
        
        // Write magic number
        dos.write(MAGIC);
        
        // Write protocol version
        dos.writeByte(PROTOCOL_VERSION);
        
        // Write message type (0x01 = PROBE)
        dos.writeByte(0x01);
        
        // Write local peer ID
        dos.writeUTF(localPeer.getPeerId());
        
        byte[] data = baos.toByteArray();
        DatagramPacket packet = new DatagramPacket(
            data, data.length, broadcastAddress, discoveryPort
        );
        
        socket.send(packet);
    }
    
    /**
     * Sends an announcement of this node's presence.
     * 
     * @throws IOException if send fails
     */
    private void sendAnnouncement() throws IOException {
        if (localPeer == null) {
            return;
        }
        
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream dos = new DataOutputStream(baos);
        
        // Write magic number
        dos.write(MAGIC);
        
        // Write protocol version
        dos.writeByte(PROTOCOL_VERSION);
        
        // Write message type (0x02 = ANNOUNCE)
        dos.writeByte(0x02);
        
        // Write peer information
        dos.writeUTF(localPeer.getPeerId());
        dos.writeUTF(localPeer.getAnonymousId());
        dos.writeUTF(localPeer.getDisplayName());
        dos.writeInt(localPeer.getDiscoveryPort());
        dos.writeInt(localPeer.getTransportPort());
        dos.writeUTF(localPeer.getNodeType().name());
        
        // Write capabilities if available
        if (localCapabilities != null) {
            byte[] capsData = localCapabilities.toBytes();
            dos.writeInt(capsData.length);
            dos.write(capsData);
        } else {
            dos.writeInt(0);
        }
        
        byte[] data = baos.toByteArray();
        DatagramPacket packet = new DatagramPacket(
            data, data.length, broadcastAddress, discoveryPort
        );
        
        socket.send(packet);
    }
    
    /**
     * Sends a probe to a specific address.
     * 
     * @param address Target address
     * @param port Target port
     * @throws IOException if send fails
     */
    private void sendProbeToAddress(InetAddress address, int port) throws IOException {
        if (localPeer == null) {
            return;
        }
        
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream dos = new DataOutputStream(baos);
        
        // Write magic number
        dos.write(MAGIC);
        
        // Write protocol version
        dos.writeByte(PROTOCOL_VERSION);
        
        // Write message type (0x03 = DIRECT_PROBE)
        dos.writeByte(0x03);
        
        // Write local peer ID
        dos.writeUTF(localPeer.getPeerId());
        
        byte[] data = baos.toByteArray();
        DatagramPacket packet = new DatagramPacket(
            data, data.length, address, port
        );
        
        socket.send(packet);
    }
    
    
    // ============ PACKET PROCESSING ============
    
    /**
     * Processes an incoming discovery packet.
     * 
     * @param packet The received packet
     */
    private void processDiscoveryPacket(DatagramPacket packet) {
        try {
            DataInputStream dis = new DataInputStream(
                new ByteArrayInputStream(packet.getData(), 0, packet.getLength())
            );
            
            // Verify magic number
            byte[] magic = new byte[4];
            dis.readFully(magic);
            if (!Arrays.equals(magic, MAGIC)) {
                return; // Not a discovery packet
            }
            
            // Read protocol version
            byte version = dis.readByte();
            if (version != PROTOCOL_VERSION) {
                return; // Unsupported version
            }
            
            // Read message type
            byte type = dis.readByte();
            
            switch (type) {
                case 0x01: // PROBE
                    handleProbePacket(packet.getAddress(), packet.getPort());
                    break;
                    
                case 0x02: // ANNOUNCE
                    handleAnnouncePacket(dis, packet.getAddress());
                    break;
                    
                case 0x03: // DIRECT_PROBE
                    handleDirectProbePacket(dis, packet.getAddress(), packet.getPort());
                    break;
                    
                default:
                    // Unknown type
            }
            
        } catch (Exception e) {
            System.err.println("[BroadcastDiscovery] Error processing packet: " + e.getMessage());
        }
    }
    
    /**
     * Handles a probe packet by sending an announcement back.
     * 
     * @param address Source address
     * @param port Source port
     * @throws IOException if send fails
     */
    private void handleProbePacket(InetAddress address, int port) throws IOException {
        if (localPeer == null) {
            return;
        }
        
        // Send announcement directly to the probing peer
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream dos = new DataOutputStream(baos);
        
        dos.write(MAGIC);
        dos.writeByte(PROTOCOL_VERSION);
        dos.writeByte(0x02); // ANNOUNCE
        dos.writeUTF(localPeer.getPeerId());
        dos.writeUTF(localPeer.getAnonymousId());
        dos.writeUTF(localPeer.getDisplayName());
        dos.writeInt(localPeer.getDiscoveryPort());
        dos.writeInt(localPeer.getTransportPort());
        dos.writeUTF(localPeer.getNodeType().name());
        
        if (localCapabilities != null) {
            byte[] capsData = localCapabilities.toBytes();
            dos.writeInt(capsData.length);
            dos.write(capsData);
        } else {
            dos.writeInt(0);
        }
        
        byte[] data = baos.toByteArray();
        DatagramPacket response = new DatagramPacket(
            data, data.length, address, port
        );
        
        socket.send(response);
    }
    
    /**
     * Handles an announcement packet from a peer.
     * 
     * @param dis Data input stream
     * @param address Source address
     * @throws IOException if reading fails
     */
    private void handleAnnouncePacket(DataInputStream dis, InetAddress address) throws IOException {
        String peerId = dis.readUTF();
        String anonymousId = dis.readUTF();
        String displayName = dis.readUTF();
        int discoveryPort = dis.readInt();
        int transportPort = dis.readInt();
        String nodeTypeStr = dis.readUTF();
        NodeType nodeType = NodeType.valueOf(nodeTypeStr);
        
        // Read capabilities
        NodeCapabilities capabilities = null;
        int capsLength = dis.readInt();
        if (capsLength > 0) {
            byte[] capsData = new byte[capsLength];
            dis.readFully(capsData);
            capabilities = NodeCapabilities.fromBytes(capsData);
        }
        
        // Check if this is our own announcement
        if (localPeer != null && peerId.equals(localPeer.getPeerId())) {
            return;
        }
        
        // Create or update peer
        NetworkPeer peer = discoveredPeers.get(peerId);
        if (peer == null) {
            // New peer
            peer = new NetworkPeer(
                peerId, anonymousId, displayName,
                address, discoveryPort, transportPort,
                nodeType, capabilities, null
            );
            discoveredPeers.put(peerId, peer);
            lastSeen.put(peerId, System.currentTimeMillis());
            
            System.out.println("[BroadcastDiscovery] Discovered peer: " + 
                             displayName + " (" + anonymousId + ") at " + address);
            
            notifyPeerDiscovered(peer);
            
        } else {
            // Existing peer - update
            peer.updateLastSeen();
            lastSeen.put(peerId, System.currentTimeMillis());
            
            // Update capabilities if changed
            if (capabilities != null) {
                peer.setCapabilities(capabilities);
                peer.setNodeType(nodeType);
            }
            
            notifyPeerUpdated(peer);
        }
    }
    
    /**
     * Handles a direct probe packet.
     * 
     * @param dis Data input stream
     * @param address Source address
     * @param port Source port
     * @throws IOException if reading fails
     */
    private void handleDirectProbePacket(DataInputStream dis, InetAddress address, int port) 
            throws IOException {
        String probingPeerId = dis.readUTF();
        
        // Check if we know this peer
        NetworkPeer peer = discoveredPeers.get(probingPeerId);
        if (peer != null) {
            peer.updateLastSeen();
            lastSeen.put(probingPeerId, System.currentTimeMillis());
        }
        
        // Send announcement back
        handleProbePacket(address, port);
    }
    
    
    // ============ NOTIFICATION METHODS ============
    
    /**
     * Notifies listeners that a peer was discovered.
     * 
     * @param peer The discovered peer
     */
    private void notifyPeerDiscovered(NetworkPeer peer) {
        for (DiscoveryListener listener : listeners) {
            try {
                listener.onPeerDiscovered(peer);
            } catch (Exception e) {
                System.err.println("[BroadcastDiscovery] Listener error: " + e.getMessage());
            }
        }
    }
    
    /**
     * Notifies listeners that a peer was updated.
     * 
     * @param peer The updated peer
     */
    private void notifyPeerUpdated(NetworkPeer peer) {
        // This is not in the interface, but we can call onPeerDiscovered again
        // or extend the interface. For now, just notify as discovered.
        notifyPeerDiscovered(peer);
    }
    
    /**
     * Notifies listeners that an error occurred.
     * 
     * @param error The error
     */
    private void notifyError(Exception error) {
        for (DiscoveryListener listener : listeners) {
            try {
                listener.onDiscoveryError(error);
            } catch (Exception e) {
                // Ignore
            }
        }
    }
    
    
    // ============ STATISTICS ============
    
    /**
     * Gets the number of discovered peers.
     * 
     * @return Peer count
     */
    public int getDiscoveredPeerCount() {
        return discoveredPeers.size();
    }
    
    /**
     * Gets the list of discovered peers.
     * 
     * @return List of peers
     */
    public List<NetworkPeer> getDiscoveredPeers() {
        return new ArrayList<>(discoveredPeers.values());
    }
    
    /**
     * Gets statistics about discovery.
     * 
     * @return Map of statistics
     */
    public Map<String, Object> getStatistics() {
        Map<String, Object> stats = new HashMap<>();
        
        stats.put("peers.discovered", discoveredPeers.size());
        stats.put("discovery.interval", discoveryInterval);
        stats.put("broadcast.address", broadcastAddress.toString());
        stats.put("discovery.port", discoveryPort);
        stats.put("running", running);
        
        return stats;
    }
}