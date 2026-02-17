package lan.anonymous.transport;

import lan.anonymous.core.Node;
import lan.anonymous.peer.NetworkPeer;
import lan.anonymous.message.NodeMessage;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Represents a route through the anonymous network.
 */
public class Route {
    
    private final String routeId;
    private final List<RouteHop> hops;
    private final NetworkPeer finalRecipient;
    private final long createdAt;
    
    public Route(NetworkPeer finalRecipient) {
        this.routeId = UUID.randomUUID().toString();
        this.hops = new ArrayList<>();
        this.finalRecipient = finalRecipient;
        this.createdAt = System.currentTimeMillis();
    }
    
    public void addHop(NetworkPeer peer, byte[] encryptedForHop) {
        RouteHop hop = new RouteHop(
            peer.getPeerId(),
            peer.getAddress(),
            peer.getPort(),
            encryptedForHop
        );
        hops.add(hop);
    }
    
    public RouteHop getHop(int index) {
        if (index >= 0 && index < hops.size()) {
            return hops.get(index);
        }
        return null;
    }
    
    public int getHopCount() {
        return hops.size();
    }
    
    public byte[][] createOnionLayers(NodeMessage message) {
        // Create onion encryption layers
        // Layer 0 is innermost (for final recipient)
        // Layer n-1 is outermost (for first hop)
        byte[][] layers = new byte[hops.size()][];
        
        // Start with the message
        byte[] currentLayer = message.toBytes();
        
        // Add layers from last hop to first
        for (int i = hops.size() - 1; i >= 0; i--) {
            RouteHop hop = hops.get(i);
            // Encrypt currentLayer with hop's public key
            // Add routing information
            // layers[i] = encrypted result
        }
        
        return layers;
    }
    
    public String getRouteId() { return routeId; }
    public List<RouteHop> getHops() { return new ArrayList<>(hops); }
    public NetworkPeer getFinalRecipient() { return finalRecipient; }
    public long getCreatedAt() { return createdAt; }
    public boolean isExpired() { 
        return System.currentTimeMillis() - createdAt > 30000; // 30 seconds
    }
}