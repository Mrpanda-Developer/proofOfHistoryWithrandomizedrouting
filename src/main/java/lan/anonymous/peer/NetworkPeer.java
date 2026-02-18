package lan.anonymous.peer;

import lan.anonymous.core.NodeCapabilities;
import lan.anonymous.core.NodeType;

import java.net.InetAddress;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Represents a peer node in the anonymous network.
 * Contains all information about a remote node including its
 * identity, network addresses, capabilities, and connection statistics.
 * 
 * This class is immutable except for lastSeen and statistics that
 * are updated regularly.
 */
public class NetworkPeer {
    
    // ============ FIELDS ============
    
    /** Unique identifier for this peer */
    private final String peerId;
    
    /** Anonymous ID of the peer (format: "anon_..." ) */
    private final String anonymousId;
    
    /** Display name chosen by the peer */
    private final String displayName;
    
    /** IP address of the peer */
    private final InetAddress address;
    
    /** Port for discovery broadcasts */
    private final int discoveryPort;
    
    /** Port for message transport */
    private final int transportPort;
    
    /** Type of node (FULL, MIX, LIGHT, etc.) */
    private NodeType nodeType;
    
    /** Capabilities of this peer */
    private NodeCapabilities capabilities;
    
    /** Public key for cryptographic operations */
    private java.security.PublicKey publicKey;
    
    /** Timestamp of last seen activity */
    private volatile long lastSeen;
    
    /** Connection statistics */
    private final AtomicInteger successfulConnections;
    private final AtomicInteger failedConnections;
    private volatile long averageLatency;
    private volatile int reliability; // 0-100
    
    /** Additional metadata */
    private final Map<String, Object> metadata;
    
    /** Lock for updating statistics */
    private final Object statsLock;
    
    
    // ============ CONSTRUCTORS ============
    
    /**
     * Creates a new NetworkPeer with minimal information.
     * 
     * @param peerId Unique identifier
     * @param anonymousId Anonymous ID
     * @param displayName Display name
     * @param address IP address
     * @param discoveryPort Discovery port
     * @param transportPort Transport port
     */
    public NetworkPeer(String peerId, String anonymousId, String displayName,
                      InetAddress address, int discoveryPort, int transportPort) {
        this.peerId = peerId;
        this.anonymousId = anonymousId;
        this.displayName = displayName;
        this.address = address;
        this.discoveryPort = discoveryPort;
        this.transportPort = transportPort;
        this.nodeType = NodeType.LIGHT_NODE;
        this.lastSeen = System.currentTimeMillis();
        this.successfulConnections = new AtomicInteger(0);
        this.failedConnections = new AtomicInteger(0);
        this.averageLatency = 0;
        this.reliability = 100;
        this.metadata = new HashMap<>();
        this.statsLock = new Object();
    }
    
    /**
     * Creates a new NetworkPeer with full information.
     * 
     * @param peerId Unique identifier
     * @param anonymousId Anonymous ID
     * @param displayName Display name
     * @param address IP address
     * @param discoveryPort Discovery port
     * @param transportPort Transport port
     * @param nodeType Type of node
     * @param capabilities Node capabilities
     * @param publicKey Public key
     */
    public NetworkPeer(String peerId, String anonymousId, String displayName,
                      InetAddress address, int discoveryPort, int transportPort,
                      NodeType nodeType, NodeCapabilities capabilities,
                      java.security.PublicKey publicKey) {
        this(peerId, anonymousId, displayName, address, discoveryPort, transportPort);
        this.nodeType = nodeType;
        this.capabilities = capabilities;
        this.publicKey = publicKey;
    }
    
    
    // ============ GETTERS ============
    
    /**
     * Gets the unique peer ID.
     * 
     * @return Peer ID
     */
    public String getPeerId() {
        return peerId;
    }
    
    /**
     * Gets the anonymous ID.
     * 
     * @return Anonymous ID
     */
    public String getAnonymousId() {
        return anonymousId;
    }
    
    /**
     * Gets the display name.
     * 
     * @return Display name
     */
    public String getDisplayName() {
        return displayName;
    }
    
    /**
     * Gets the IP address.
     * 
     * @return IP address
     */
    public InetAddress getAddress() {
        return address;
    }
    
    /**
     * Gets the discovery port.
     * 
     * @return Discovery port
     */
    public int getDiscoveryPort() {
        return discoveryPort;
    }
    
    /**
     * Gets the transport port.
     * 
     * @return Transport port
     */
    public int getTransportPort() {
        return transportPort;
    }
    
    /**
     * Gets the node type.
     * 
     * @return Node type
     */
    public NodeType getNodeType() {
        return nodeType;
    }
    
    /**
     * Gets the node capabilities.
     * 
     * @return Capabilities, or null if unknown
     */
    public NodeCapabilities getCapabilities() {
        return capabilities;
    }
    
    /**
     * Gets the public key.
     * 
     * @return Public key, or null if unknown
     */
    public java.security.PublicKey getPublicKey() {
        return publicKey;
    }
    
    /**
     * Gets the last seen timestamp.
     * 
     * @return Last seen time in milliseconds
     */
    public long getLastSeen() {
        return lastSeen;
    }
    
    /**
     * Gets the number of successful connections.
     * 
     * @return Success count
     */
    public int getSuccessfulConnections() {
        return successfulConnections.get();
    }
    
    /**
     * Gets the number of failed connections.
     * 
     * @return Failure count
     */
    public int getFailedConnections() {
        return failedConnections.get();
    }
    
    /**
     * Gets the average latency in milliseconds.
     * 
     * @return Average latency
     */
    public long getAverageLatency() {
        return averageLatency;
    }
    
    /**
     * Gets the reliability percentage.
     * 
     * @return Reliability (0-100)
     */
    public int getReliability() {
        return reliability;
    }
    
    /**
     * Gets metadata value by key.
     * 
     * @param key Metadata key
     * @return Metadata value, or null if not found
     */
    public Object getMetadata(String key) {
        return metadata.get(key);
    }
    
    /**
     * Gets all metadata.
     * 
     * @return Copy of metadata map
     */
    public Map<String, Object> getAllMetadata() {
        return new HashMap<>(metadata);
    }
    
    
    // ============ SETTERS ============
    
    /**
     * Sets the node type.
     * 
     * @param nodeType New node type
     */
    public void setNodeType(NodeType nodeType) {
        this.nodeType = nodeType;
    }
    
    /**
     * Sets the node capabilities.
     * 
     * @param capabilities New capabilities
     */
    public void setCapabilities(NodeCapabilities capabilities) {
        this.capabilities = capabilities;
    }
    
    /**
     * Sets the public key.
     * 
     * @param publicKey New public key
     */
    public void setPublicKey(java.security.PublicKey publicKey) {
        this.publicKey = publicKey;
    }
    
    /**
     * Adds metadata.
     * 
     * @param key Metadata key
     * @param value Metadata value
     */
    public void addMetadata(String key, Object value) {
        metadata.put(key, value);
    }
    
    
    // ============ UPDATE METHODS ============
    
    /**
     * Updates the last seen timestamp to now.
     */
    public void updateLastSeen() {
        this.lastSeen = System.currentTimeMillis();
    }
    
    /**
     * Records a successful connection with latency measurement.
     * 
     * @param latencyMs Latency in milliseconds
     */
    public void recordSuccess(long latencyMs) {
        successfulConnections.incrementAndGet();
        
        synchronized (statsLock) {
            // Update average latency
            int total = successfulConnections.get();
            averageLatency = (averageLatency * (total - 1) + latencyMs) / total;
            
            // Update reliability
            updateReliability();
        }
    }
    
    /**
     * Records a failed connection.
     */
    public void recordFailure() {
        failedConnections.incrementAndGet();
        
        synchronized (statsLock) {
            updateReliability();
        }
    }
    
    /**
     * Updates the reliability percentage based on success/failure ratio.
     */
    private void updateReliability() {
        int total = successfulConnections.get() + failedConnections.get();
        if (total == 0) {
            reliability = 100;
        } else {
            reliability = (successfulConnections.get() * 100) / total;
        }
    }
    
    
    // ============ STATUS CHECKS ============
    
    /**
     * Checks if the peer is currently active.
     * A peer is considered active if seen within the last 60 seconds.
     * 
     * @return true if active
     */
    public boolean isActive() {
        return (System.currentTimeMillis() - lastSeen) < 60000;
    }
    
    /**
     * Checks if the peer is considered reliable.
     * A peer is reliable if reliability >= 80%.
     * 
     * @return true if reliable
     */
    public boolean isReliable() {
        return reliability >= 80;
    }
    
    /**
     * Checks if this peer can act as an entry node.
     * 
     * @return true if can be entry node
     */
    public boolean canActAsEntry() {
        return capabilities != null && capabilities.canActAsEntry();
    }
    
    /**
     * Checks if this peer can act as a mix node.
     * 
     * @return true if can be mix node
     */
    public boolean canActAsMix() {
        return capabilities != null && capabilities.canActAsMix();
    }
    
    /**
     * Checks if this peer can act as an exit node.
     * 
     * @return true if can be exit node
     */
    public boolean canActAsExit() {
        return capabilities != null && capabilities.canActAsExit();
    }
    
    
    // ============ UTILITY METHODS ============
    
    /**
     * Gets the connection success rate.
     * 
     * @return Success rate as percentage
     */
    public double getSuccessRate() {
        int total = successfulConnections.get() + failedConnections.get();
        if (total == 0) {
            return 100.0;
        }
        return (successfulConnections.get() * 100.0) / total;
    }
    
    /**
     * Gets a string representation of the peer's address.
     * 
     * @return Address string (IP:port)
     */
    public String getAddressString() {
        return address.getHostAddress() + ":" + transportPort;
    }
    
    /**
     * Creates a handshake message for this peer.
     * 
     * @return Handshake string
     */
    public String createHandshakeMessage() {
        return String.format("PEER|%s|%s|%s|%d|%d",
            peerId, anonymousId, displayName, discoveryPort, transportPort);
    }
    
    
    // ============ OBJECT OVERRIDES ============
    
    @Override
    public String toString() {
        return String.format("NetworkPeer{id='%s', name='%s', addr=%s, type=%s, active=%s}",
            anonymousId, displayName, getAddressString(), nodeType, isActive());
    }
    
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        NetworkPeer that = (NetworkPeer) o;
        return Objects.equals(peerId, that.peerId);
    }
    
    @Override
    public int hashCode() {
        return Objects.hash(peerId);
    }
}