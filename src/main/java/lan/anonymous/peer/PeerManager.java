package lan.anonymous.peer;

import lan.anonymous.core.NodeCapabilities;
import lan.anonymous.core.NodeType;

import java.net.InetAddress;
import java.security.PublicKey;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * PeerManager is responsible for managing all known peers in the network.
 * It handles:
 * - Adding and removing peers
 * - Tracking peer status and statistics
 * - Filtering peers based on capabilities
 * - Peer cleanup and timeout management
 * - Event notification for peer changes
 * 
 * This class is thread-safe and can be accessed from multiple threads.
 */
public class PeerManager {
    
    // ============ CONSTANTS ============
    
    /** Time in milliseconds before a peer is considered inactive */
    private static final long PEER_TIMEOUT_MS = 60000; // 60 seconds
    
    /** Time in milliseconds between cleanup runs */
    private static final long CLEANUP_INTERVAL_MS = 30000; // 30 seconds
    
    /** Maximum number of peers to store */
    private static final int MAX_PEERS = 1000;
    
    
    // ============ FIELDS ============
    
    /** Map of peer ID to NetworkPeer */
    private final Map<String, NetworkPeer> peers;
    
    /** Map of anonymous ID to peer ID for quick lookup */
    private final Map<String, String> anonymousToPeerId;
    
    /** Map of IP address to peer ID for quick lookup */
    private final Map<InetAddress, String> addressToPeerId;
    
    /** Map of peer type to list of peer IDs */
    private final Map<NodeType, List<String>> peersByType;
    
    /** List of peer listeners */
    private final List<PeerListener> listeners;
    
    /** Statistics */
    private final AtomicInteger totalPeersDiscovered;
    private final AtomicInteger totalPeersLost;
    
    /** Scheduled executor for cleanup tasks */
    private final ScheduledExecutorService scheduler;
    
    /** Running flag */
    private volatile boolean running;
    
    /** Lock for thread safety */
    private final Object lock;
    
    
    // ============ CONSTRUCTOR ============
    
    /**
     * Creates a new PeerManager.
     */
    public PeerManager() {
        this.peers = new ConcurrentHashMap<>();
        this.anonymousToPeerId = new ConcurrentHashMap<>();
        this.addressToPeerId = new ConcurrentHashMap<>();
        this.peersByType = new ConcurrentHashMap<>();
        this.listeners = new CopyOnWriteArrayList<>();
        this.totalPeersDiscovered = new AtomicInteger(0);
        this.totalPeersLost = new AtomicInteger(0);
        this.scheduler = Executors.newScheduledThreadPool(1);
        this.lock = new Object();
        this.running = false;
        
        // Initialize type maps
        for (NodeType type : NodeType.values()) {
            peersByType.put(type, new CopyOnWriteArrayList<>());
        }
    }
    
    
    // ============ LIFECYCLE ============
    
    /**
     * Starts the peer manager and begins cleanup tasks.
     */
    public void start() {
        synchronized (lock) {
            if (running) {
                return;
            }
            running = true;
        }
        
        // Start cleanup task
        scheduler.scheduleAtFixedRate(
            this::cleanupInactivePeers,
            CLEANUP_INTERVAL_MS,
            CLEANUP_INTERVAL_MS,
            TimeUnit.MILLISECONDS
        );
        
        System.out.println("[PeerManager] Started");
    }
    
    /**
     * Stops the peer manager and cleans up resources.
     */
    public void stop() {
        synchronized (lock) {
            if (!running) {
                return;
            }
            running = false;
        }
        
        scheduler.shutdown();
        try {
            if (!scheduler.awaitTermination(5, TimeUnit.SECONDS)) {
                scheduler.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        
        clearAllPeers();
        System.out.println("[PeerManager] Stopped");
    }
    
    
    // ============ PEER ADDITION ============
    
    /**
     * Adds a new peer to the manager.
     * 
     * @param peer The peer to add
     * @return true if the peer was added, false if it already exists
     */
    public boolean addPeer(NetworkPeer peer) {
        if (peer == null) {
            return false;
        }
        
        synchronized (lock) {
            // Check if we already have this peer
            if (peers.containsKey(peer.getPeerId())) {
                // Update last seen
                peers.get(peer.getPeerId()).updateLastSeen();
                return false;
            }
            
            // Check maximum peers
            if (peers.size() >= MAX_PEERS) {
                // Try to remove oldest inactive peer
                removeOldestInactivePeer();
            }
            
            // Add to maps
            peers.put(peer.getPeerId(), peer);
            anonymousToPeerId.put(peer.getAnonymousId(), peer.getPeerId());
            addressToPeerId.put(peer.getAddress(), peer.getPeerId());
            peersByType.get(peer.getNodeType()).add(peer.getPeerId());
            
            totalPeersDiscovered.incrementAndGet();
            
            System.out.println("[PeerManager] Peer added: " + peer.getDisplayName() +
                             " (" + peer.getAnonymousId() + ")");
            
            // Notify listeners
            notifyPeerAdded(peer);
            
            return true;
        }
    }
    
    /**
     * Creates and adds a new peer from handshake data.
     * 
     * @param peerId Peer ID
     * @param anonymousId Anonymous ID
     * @param displayName Display name
     * @param address IP address
     * @param discoveryPort Discovery port
     * @param transportPort Transport port
     * @return The created peer
     */
    public NetworkPeer addPeer(String peerId, String anonymousId, String displayName,
                              InetAddress address, int discoveryPort, int transportPort) {
        NetworkPeer peer = new NetworkPeer(
            peerId, anonymousId, displayName,
            address, discoveryPort, transportPort
        );
        addPeer(peer);
        return peer;
    }
    
    /**
     * Creates and adds a new peer with full information.
     * 
     * @param peerId Peer ID
     * @param anonymousId Anonymous ID
     * @param displayName Display name
     * @param address IP address
     * @param discoveryPort Discovery port
     * @param transportPort Transport port
     * @param nodeType Node type
     * @param capabilities Node capabilities
     * @param publicKey Public key
     * @return The created peer
     */
    public NetworkPeer addPeer(String peerId, String anonymousId, String displayName,
                              InetAddress address, int discoveryPort, int transportPort,
                              NodeType nodeType, NodeCapabilities capabilities,
                              PublicKey publicKey) {
        NetworkPeer peer = new NetworkPeer(
            peerId, anonymousId, displayName,
            address, discoveryPort, transportPort,
            nodeType, capabilities, publicKey
        );
        addPeer(peer);
        return peer;
    }
    
    
    // ============ PEER REMOVAL ============
    
    /**
     * Removes a peer by its ID.
     * 
     * @param peerId The peer ID to remove
     * @return The removed peer, or null if not found
     */
    public NetworkPeer removePeer(String peerId) {
        synchronized (lock) {
            NetworkPeer peer = peers.remove(peerId);
            if (peer != null) {
                // Remove from all maps
                anonymousToPeerId.remove(peer.getAnonymousId());
                addressToPeerId.remove(peer.getAddress());
                peersByType.get(peer.getNodeType()).remove(peerId);
                
                totalPeersLost.incrementAndGet();
                
                System.out.println("[PeerManager] Peer removed: " + peer.getDisplayName());
                
                // Notify listeners
                notifyPeerRemoved(peer);
            }
            return peer;
        }
    }
    
    /**
     * Removes a peer by its anonymous ID.
     * 
     * @param anonymousId The anonymous ID
     * @return The removed peer, or null if not found
     */
    public NetworkPeer removePeerByAnonymousId(String anonymousId) {
        String peerId = anonymousToPeerId.get(anonymousId);
        if (peerId != null) {
            return removePeer(peerId);
        }
        return null;
    }
    
    /**
     * Removes a peer by its IP address.
     * 
     * @param address The IP address
     * @return The removed peer, or null if not found
     */
    public NetworkPeer removePeerByAddress(InetAddress address) {
        String peerId = addressToPeerId.get(address);
        if (peerId != null) {
            return removePeer(peerId);
        }
        return null;
    }
    
    /**
     * Removes all peers.
     */
    public void clearAllPeers() {
        synchronized (lock) {
            List<NetworkPeer> allPeers = new ArrayList<>(peers.values());
            
            peers.clear();
            anonymousToPeerId.clear();
            addressToPeerId.clear();
            for (List<String> list : peersByType.values()) {
                list.clear();
            }
            
            for (NetworkPeer peer : allPeers) {
                notifyPeerRemoved(peer);
            }
            
            System.out.println("[PeerManager] All peers cleared");
        }
    }
    
    /**
     * Removes the oldest inactive peer when maximum is reached.
     */
    private void removeOldestInactivePeer() {
        NetworkPeer oldest = null;
        long oldestTime = Long.MAX_VALUE;
        
        for (NetworkPeer peer : peers.values()) {
            if (!peer.isActive() && peer.getLastSeen() < oldestTime) {
                oldest = peer;
                oldestTime = peer.getLastSeen();
            }
        }
        
        if (oldest != null) {
            removePeer(oldest.getPeerId());
        }
    }
    
    
    // ============ PEER RETRIEVAL ============
    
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
        String peerId = anonymousToPeerId.get(anonymousId);
        if (peerId != null) {
            return peers.get(peerId);
        }
        return null;
    }
    
    /**
     * Gets a peer by its IP address.
     * 
     * @param address The IP address
     * @return The peer, or null if not found
     */
    public NetworkPeer getPeerByAddress(InetAddress address) {
        String peerId = addressToPeerId.get(address);
        if (peerId != null) {
            return peers.get(peerId);
        }
        return null;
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
     * Gets all active peers.
     * 
     * @return List of active peers
     */
    public List<NetworkPeer> getActivePeers() {
        return peers.values().stream()
            .filter(NetworkPeer::isActive)
            .collect(Collectors.toList());
    }
    
    /**
     * Gets all inactive peers.
     * 
     * @return List of inactive peers
     */
    public List<NetworkPeer> getInactivePeers() {
        return peers.values().stream()
            .filter(p -> !p.isActive())
            .collect(Collectors.toList());
    }
    
    /**
     * Gets peers by node type.
     * 
     * @param type The node type
     * @return List of peers of that type
     */
    public List<NetworkPeer> getPeersByType(NodeType type) {
        List<String> peerIds = peersByType.get(type);
        List<NetworkPeer> result = new ArrayList<>();
        
        for (String peerId : peerIds) {
            NetworkPeer peer = peers.get(peerId);
            if (peer != null) {
                result.add(peer);
            }
        }
        
        return result;
    }
    
    /**
     * Gets peers that can act as entry nodes.
     * 
     * @return List of entry-capable peers
     */
    public List<NetworkPeer> getEntryPeers() {
        return peers.values().stream()
            .filter(NetworkPeer::canActAsEntry)
            .filter(NetworkPeer::isActive)
            .collect(Collectors.toList());
    }
    
    /**
     * Gets peers that can act as mix nodes.
     * 
     * @return List of mix-capable peers
     */
    public List<NetworkPeer> getMixPeers() {
        return peers.values().stream()
            .filter(NetworkPeer::canActAsMix)
            .filter(NetworkPeer::isActive)
            .collect(Collectors.toList());
    }
    
    /**
     * Gets peers that can act as exit nodes.
     * 
     * @return List of exit-capable peers
     */
    public List<NetworkPeer> getExitPeers() {
        return peers.values().stream()
            .filter(NetworkPeer::canActAsExit)
            .filter(NetworkPeer::isActive)
            .collect(Collectors.toList());
    }
    
    /**
     * Gets peers matching a predicate.
     * 
     * @param predicate The filter predicate
     * @return List of matching peers
     */
    public List<NetworkPeer> getPeersMatching(Predicate<NetworkPeer> predicate) {
        return peers.values().stream()
            .filter(predicate)
            .collect(Collectors.toList());
    }
    
    
    // ============ PEER UPDATES ============
    
    /**
     * Updates the last seen time for a peer.
     * 
     * @param peerId The peer ID
     */
    public void updatePeerLastSeen(String peerId) {
        NetworkPeer peer = peers.get(peerId);
        if (peer != null) {
            peer.updateLastSeen();
        }
    }
    
    /**
     * Updates the capabilities of a peer.
     * 
     * @param peerId The peer ID
     * @param capabilities New capabilities
     */
    public void updatePeerCapabilities(String peerId, NodeCapabilities capabilities) {
        NetworkPeer peer = peers.get(peerId);
        if (peer != null) {
            NodeType oldType = peer.getNodeType();
            peer.setCapabilities(capabilities);
            
            // Update type maps if node type changed
            NodeType newType = determineNodeType(capabilities);
            if (oldType != newType) {
                peersByType.get(oldType).remove(peerId);
                peersByType.get(newType).add(peerId);
                peer.setNodeType(newType);
            }
        }
    }
    
    /**
     * Updates the public key of a peer.
     * 
     * @param peerId The peer ID
     * @param publicKey New public key
     */
    public void updatePeerPublicKey(String peerId, PublicKey publicKey) {
        NetworkPeer peer = peers.get(peerId);
        if (peer != null) {
            peer.setPublicKey(publicKey);
        }
    }
    
    /**
     * Records a successful connection to a peer.
     * 
     * @param peerId The peer ID
     * @param latencyMs Latency in milliseconds
     */
    public void recordSuccess(String peerId, long latencyMs) {
        NetworkPeer peer = peers.get(peerId);
        if (peer != null) {
            peer.recordSuccess(latencyMs);
            peer.updateLastSeen();
        }
    }
    
    /**
     * Records a failed connection to a peer.
     * 
     * @param peerId The peer ID
     */
    public void recordFailure(String peerId) {
        NetworkPeer peer = peers.get(peerId);
        if (peer != null) {
            peer.recordFailure();
        }
    }
    
    /**
     * Determines node type based on capabilities.
     * 
     * @param capabilities The capabilities
     * @return The node type
     */
    private NodeType determineNodeType(NodeCapabilities capabilities) {
        if (capabilities == null) {
            return NodeType.LIGHT_NODE;
        }
        
        if (capabilities.canActAsEntry() && capabilities.canActAsMix() && capabilities.canActAsExit()) {
            return NodeType.FULL_NODE;
        } else if (capabilities.canActAsMix()) {
            return NodeType.MIX_NODE;
        } else if (capabilities.canActAsEntry()) {
            return NodeType.ENTRY_NODE;
        } else if (capabilities.canActAsExit()) {
            return NodeType.EXIT_NODE;
        } else {
            return NodeType.LIGHT_NODE;
        }
    }
    
    
    // ============ CLEANUP ============
    
    /**
     * Removes peers that haven't been seen recently.
     */
    private void cleanupInactivePeers() {
        long now = System.currentTimeMillis();
        List<String> toRemove = new ArrayList<>();
        
        for (NetworkPeer peer : peers.values()) {
            if ((now - peer.getLastSeen()) > PEER_TIMEOUT_MS) {
                toRemove.add(peer.getPeerId());
            }
        }
        
        for (String peerId : toRemove) {
            removePeer(peerId);
        }
        
        if (!toRemove.isEmpty()) {
            System.out.println("[PeerManager] Cleaned up " + toRemove.size() + " inactive peers");
        }
    }
    
    
    // ============ LISTENER MANAGEMENT ============
    
    /**
     * Adds a peer listener.
     * 
     * @param listener The listener to add
     */
    public void addListener(PeerListener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }
    
    /**
     * Removes a peer listener.
     * 
     * @param listener The listener to remove
     */
    public void removeListener(PeerListener listener) {
        listeners.remove(listener);
    }
    
    /**
     * Notifies listeners that a peer was added.
     * 
     * @param peer The added peer
     */
    private void notifyPeerAdded(NetworkPeer peer) {
        for (PeerListener listener : listeners) {
            try {
                listener.onPeerAdded(peer);
            } catch (Exception e) {
                System.err.println("[PeerManager] Listener error: " + e.getMessage());
            }
        }
    }
    
    /**
     * Notifies listeners that a peer was removed.
     * 
     * @param peer The removed peer
     */
    private void notifyPeerRemoved(NetworkPeer peer) {
        for (PeerListener listener : listeners) {
            try {
                listener.onPeerRemoved(peer);
            } catch (Exception e) {
                System.err.println("[PeerManager] Listener error: " + e.getMessage());
            }
        }
    }
    
    /**
     * Notifies listeners that a peer was updated.
     * 
     * @param peer The updated peer
     */
    private void notifyPeerUpdated(NetworkPeer peer) {
        for (PeerListener listener : listeners) {
            try {
                listener.onPeerUpdated(peer);
            } catch (Exception e) {
                System.err.println("[PeerManager] Listener error: " + e.getMessage());
            }
        }
    }
    
    
    // ============ STATISTICS ============
    
    /**
     * Gets the total number of peers.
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
        return (int) peers.values().stream()
            .filter(NetworkPeer::isActive)
            .count();
    }
    
    /**
     * Gets the total number of peers discovered since start.
     * 
     * @return Total discovered count
     */
    public int getTotalPeersDiscovered() {
        return totalPeersDiscovered.get();
    }
    
    /**
     * Gets the total number of peers lost since start.
     * 
     * @return Total lost count
     */
    public int getTotalPeersLost() {
        return totalPeersLost.get();
    }
    
    /**
     * Gets peer statistics.
     * 
     * @return Map of statistics
     */
    public Map<String, Object> getStatistics() {
        Map<String, Object> stats = new HashMap<>();
        
        stats.put("peers.total", getPeerCount());
        stats.put("peers.active", getActivePeerCount());
        stats.put("peers.discovered.total", totalPeersDiscovered.get());
        stats.put("peers.lost.total", totalPeersLost.get());
        
        // Count by type
        for (NodeType type : NodeType.values()) {
            stats.put("peers.type." + type.name().toLowerCase(), 
                     peersByType.get(type).size());
        }
        
        return stats;
    }
    
    
    // ============ UTILITY METHODS ============
    
    /**
     * Checks if a peer exists.
     * 
     * @param peerId The peer ID
     * @return true if the peer exists
     */
    public boolean hasPeer(String peerId) {
        return peers.containsKey(peerId);
    }
    
    /**
     * Checks if a peer exists by anonymous ID.
     * 
     * @param anonymousId The anonymous ID
     * @return true if the peer exists
     */
    public boolean hasPeerByAnonymousId(String anonymousId) {
        return anonymousToPeerId.containsKey(anonymousId);
    }
    
    /**
     * Checks if a peer exists by address.
     * 
     * @param address The IP address
     * @return true if the peer exists
     */
    public boolean hasPeerByAddress(InetAddress address) {
        return addressToPeerId.containsKey(address);
    }
    
    
    // ============ INNER INTERFACE ============
    
    /**
     * Listener interface for peer events.
     */
    public interface PeerListener {
        /**
         * Called when a peer is added.
         * 
         * @param peer The added peer
         */
        void onPeerAdded(NetworkPeer peer);
        
        /**
         * Called when a peer is removed.
         * 
         * @param peer The removed peer
         */
        void onPeerRemoved(NetworkPeer peer);
        
        /**
         * Called when a peer is updated.
         * 
         * @param peer The updated peer
         */
        void onPeerUpdated(NetworkPeer peer);
    }
}