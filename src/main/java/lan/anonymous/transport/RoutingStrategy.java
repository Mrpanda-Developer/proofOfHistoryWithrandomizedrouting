package lan.anonymous.transport;

import lan.anonymous.core.Node;
import lan.anonymous.peer.NetworkPeer;

/**
 * Strategy interface for routing decisions.
 */
public interface RoutingStrategy {
    
    /**
     * Creates a route from source to destination.
     */
    Route createRoute(Node source, NetworkPeer destination, int minHops, int maxHops);
    
    /**
     * Calculates delay for a packet at a given hop.
     */
    int calculateDelay(int hopNumber);
    
    /**
     * Determines if padding should be added.
     */
    boolean shouldAddPadding(TransportPacket packet);
    
    /**
     * Generates padding bytes.
     */
    byte[] generatePadding(int size);
}