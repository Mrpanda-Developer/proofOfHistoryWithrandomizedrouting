package lan.anonymous.peer;

import lan.anonymous.core.NodeCapabilities;

import java.net.InetAddress;
import java.util.List;

/**
 * Strategy interface for peer discovery in the anonymous network.
 * Different implementations can provide different discovery mechanisms:
 * - Broadcast discovery (UDP broadcast)
 * - Multicast discovery
 * - Centralized rendezvous server
 * - DHT-based discovery
 * 
 * This interface allows the peer discovery mechanism to be swapped
 * without changing the rest of the system.
 */
public interface PeerDiscoveryStrategy {
    
    /**
     * Starts the peer discovery process.
     * This method should be non-blocking and start background threads.
     */
    void startDiscovery();
    
    /**
     * Stops the peer discovery process.
     * Should clean up all resources and stop background threads.
     */
    void stopDiscovery();
    
    /**
     * Performs a single discovery cycle to find peers.
     * 
     * @return List of discovered peers
     */
    List<NetworkPeer> discoverPeers();
    
    /**
     * Announces this node's presence to the network.
     * 
     * @param peer The local peer information to announce
     * @param capabilities The capabilities of this node
     */
    void announcePresence(NetworkPeer peer, NodeCapabilities capabilities);
    
    /**
     * Sends a discovery probe to a specific address.
     * Used for targeted discovery when an address is known.
     * 
     * @param address The target address
     * @param port The target port
     * @return The discovered peer, or null if none found
     */
    NetworkPeer probePeer(InetAddress address, int port);
    
    /**
     * Checks if the discovery mechanism is currently running.
     * 
     * @return true if discovery is active
     */
    boolean isRunning();
    
    /**
     * Gets the discovery interval in milliseconds.
     * 
     * @return Discovery interval
     */
    long getDiscoveryInterval();
    
    /**
     * Sets the discovery interval.
     * 
     * @param intervalMs Interval in milliseconds
     */
    void setDiscoveryInterval(long intervalMs);
    
    /**
     * Adds a listener for discovery events.
     * 
     * @param listener The listener to add
     */
    void addDiscoveryListener(DiscoveryListener listener);
    
    /**
     * Removes a discovery listener.
     * 
     * @param listener The listener to remove
     */
    void removeDiscoveryListener(DiscoveryListener listener);
    
    
    /**
     * Listener interface for discovery events.
     */
    interface DiscoveryListener {
        /**
         * Called when a new peer is discovered.
         * 
         * @param peer The discovered peer
         */
        void onPeerDiscovered(NetworkPeer peer);
        
        /**
         * Called when a peer is lost (no longer responding).
         * 
         * @param peer The lost peer
         */
        void onPeerLost(NetworkPeer peer);
        
        /**
         * Called when discovery encounters an error.
         * 
         * @param error The error that occurred
         */
        void onDiscoveryError(Exception error);
    }
}