package lan.anonymous.transport;

import lan.anonymous.core.Node;
import lan.anonymous.core.NodeCapabilities;
import lan.anonymous.peer.NetworkPeer;
import lan.anonymous.config.Configuration;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Default implementation of RoutingStrategy.
 * Uses random path selection with Gaussian delays.
 */
public class DefaultRoutingStrategy implements RoutingStrategy {
    
    private final Configuration config;
    private final Random random;
    private final int minDelay;
    private final int maxDelay;
    private final int paddingSize;
    private final boolean paddingEnabled;
    
    public DefaultRoutingStrategy(Configuration config) {
        this.config = config;
        this.random = new SecureRandom();
        this.minDelay = config.getMinDelayMs();
        this.maxDelay = config.getMaxDelayMs();
        this.paddingSize = config.getPaddingSize();
        this.paddingEnabled = config.isPaddingEnabled();
    }
    
    @Override
    public Route createRoute(Node source, NetworkPeer destination, int minHops, int maxHops) {
        // Select number of hops
        int hopCount = minHops + random.nextInt(maxHops - minHops + 1);
        
        // Create route
        Route route = new Route(destination);
        
        // Select entry node
        List<NetworkPeer> entryNodes = getPeersByCapability(source, "entry");
        if (!entryNodes.isEmpty()) {
            NetworkPeer entry = entryNodes.get(random.nextInt(entryNodes.size()));
            route.addHop(entry, new byte[0]); // Empty for now
        }
        
        // Select mix nodes
        List<NetworkPeer> mixNodes = getPeersByCapability(source, "mix");
        for (int i = 1; i < hopCount - 1; i++) {
            if (!mixNodes.isEmpty()) {
                NetworkPeer mix = mixNodes.get(random.nextInt(mixNodes.size()));
                route.addHop(mix, new byte[0]);
            }
        }
        
        // Add destination as final hop
        route.addHop(destination, new byte[0]);
        
        return route;
    }
    
    @Override
    public int calculateDelay(int hopNumber) {
        // Gaussian distribution around base delay
        double gaussian = random.nextGaussian();
        int baseDelay = (minDelay + maxDelay) / 2;
        int range = (maxDelay - minDelay) / 2;
        
        int delay = baseDelay + (int)(gaussian * range);
        
        // More delay on early hops for anonymity
        if (hopNumber < 2) {
            delay = (int)(delay * 1.5);
        }
        
        return Math.max(minDelay, Math.min(maxDelay, delay));
    }
    
    @Override
    public boolean shouldAddPadding(TransportPacket packet) {
        return paddingEnabled && packet.getType() == TransportPacket.PacketType.MESSAGE;
    }
    
    @Override
    public byte[] generatePadding(int size) {
        if (size <= 0) return new byte[0];
        
        byte[] padding = new byte[size];
        random.nextBytes(padding);
        return padding;
    }
    
    private List<NetworkPeer> getPeersByCapability(Node node, String capability) {
        List<NetworkPeer> result = new ArrayList<>();
        
        for (NetworkPeer peer : node.getActivePeers()) {
            NodeCapabilities caps = peer.getCapabilities();
            if (caps == null) continue;
            
            switch (capability) {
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
}