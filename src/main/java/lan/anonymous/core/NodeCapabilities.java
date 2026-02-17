package lan.anonymous.core;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * Simplified NodeCapabilities with only essential features
 * for the anonymous network.
 */
public class NodeCapabilities implements Serializable {
    
    private static final long serialVersionUID = 1L;
    
    // ============ BASIC CAPABILITIES ============
    private boolean canActAsEntry;      // Can receive messages from clients
    private boolean canActAsMix;        // Can mix and forward messages
    private boolean canActAsExit;       // Can deliver messages to recipients
    private boolean canGeneratePoH;      // Can create Proof of History records
    private boolean hasStorage;          // Can store messages
    
    // ============ TRANSPORT CAPABILITIES ============
    private int minHops;                 // Minimum number of hops in route
    private int maxHops;                 // Maximum number of hops in route
    private int defaultHops;              // Default number of hops
    private int minDelayMs;               // Minimum mix delay
    private int maxDelayMs;               // Maximum mix delay
    private int mixBatchSize;              // Number of packets to mix at once
    private int maxConnections;            // Maximum concurrent connections
    private boolean supportsPadding;       // Adds padding to packets
    
    // ============ CRYPTO CAPABILITIES ============
    private List<String> supportedCiphers; // e.g., "AES-256", "RSA-2048"
    private List<String> supportedHashes;  // e.g., "SHA-256"
    private int currentLoad;                // Current load 0-100%
    private int reliability;                 // Reliability 0-100%
    
    // ============ CONSTRUCTOR ============
    
    /**
     * Default constructor with basic capabilities
     */
    public NodeCapabilities() {
        // Basic defaults
        this.canActAsEntry = false;
        this.canActAsMix = false;
        this.canActAsExit = false;
        this.canGeneratePoH = true;
        this.hasStorage = false;
        
        // Transport defaults
        this.minHops = 1;
        this.maxHops = 3;
        this.defaultHops = 3;
        this.minDelayMs = 100;
        this.maxDelayMs = 2000;
        this.mixBatchSize = 5;
        this.maxConnections = 10;
        this.supportsPadding = true;
        
        // Crypto defaults
        this.supportedCiphers = new ArrayList<>();
        this.supportedCiphers.add("AES-256");
        this.supportedCiphers.add("RSA-2048");
        
        this.supportedHashes = new ArrayList<>();
        this.supportedHashes.add("SHA-256");
        
        this.currentLoad = 0;
        this.reliability = 100;
    }
    
    // ============ FACTORY METHODS ============
    
    /**
     * Creates capabilities for a full node (entry, mix, exit)
     */
    public static NodeCapabilities createFullNode() {
        NodeCapabilities caps = new NodeCapabilities();
        caps.canActAsEntry = true;
        caps.canActAsMix = true;
        caps.canActAsExit = true;
        caps.canGeneratePoH = true;
        caps.hasStorage = true;
        
        caps.minHops = 3;
        caps.maxHops = 5;
        caps.defaultHops = 3;
        caps.mixBatchSize = 10;
        caps.maxConnections = 50;
        
        return caps;
    }
    
    /**
     * Creates capabilities for a mix node (only mixing)
     */
    public static NodeCapabilities createMixNode() {
        NodeCapabilities caps = new NodeCapabilities();
        caps.canActAsEntry = false;
        caps.canActAsMix = true;
        caps.canActAsExit = false;
        caps.canGeneratePoH = true;
        
        caps.minDelayMs = 500;
        caps.maxDelayMs = 3000;
        caps.mixBatchSize = 15;
        
        return caps;
    }
    
    /**
     * Creates capabilities for a client node (no mixing)
     */
    public static NodeCapabilities createClientNode() {
        NodeCapabilities caps = new NodeCapabilities();
        caps.canActAsEntry = false;
        caps.canActAsMix = false;
        caps.canActAsExit = false;
        caps.canGeneratePoH = false; // Clients trust others for PoH
        caps.hasStorage = false;
        
        caps.minHops = 3; // Must use at least 3 hops for anonymity
        caps.maxHops = 5;
        caps.maxConnections = 5;
        
        return caps;
    }
    
    // ============ GETTERS AND SETTERS ============
    
    public boolean canActAsEntry() { return canActAsEntry; }
    public void setCanActAsEntry(boolean can) { this.canActAsEntry = can; }
    
    public boolean canActAsMix() { return canActAsMix; }
    public void setCanActAsMix(boolean can) { this.canActAsMix = can; }
    
    public boolean canActAsExit() { return canActAsExit; }
    public void setCanActAsExit(boolean can) { this.canActAsExit = can; }
    
    public boolean canGeneratePoH() { return canGeneratePoH; }
    public void setCanGeneratePoH(boolean can) { this.canGeneratePoH = can; }
    
    public boolean hasStorage() { return hasStorage; }
    public void setHasStorage(boolean has) { this.hasStorage = has; }
    
    public int getMinHops() { return minHops; }
    public void setMinHops(int min) { this.minHops = min; }
    
    public int getMaxHops() { return maxHops; }
    public void setMaxHops(int max) { this.maxHops = max; }
    
    public int getDefaultHops() { return defaultHops; }
    public void setDefaultHops(int hops) { this.defaultHops = hops; }
    
    public int getMinDelayMs() { return minDelayMs; }
    public void setMinDelayMs(int min) { this.minDelayMs = min; }
    
    public int getMaxDelayMs() { return maxDelayMs; }
    public void setMaxDelayMs(int max) { this.maxDelayMs = max; }
    
    public int getMixBatchSize() { return mixBatchSize; }
    public void setMixBatchSize(int size) { this.mixBatchSize = size; }
    
    public int getMaxConnections() { return maxConnections; }
    public void setMaxConnections(int max) { this.maxConnections = max; }
    
    public boolean supportsPadding() { return supportsPadding; }
    public void setSupportsPadding(boolean pad) { this.supportsPadding = pad; }
    
    public List<String> getSupportedCiphers() { return supportedCiphers; }
    public void addSupportedCipher(String cipher) { this.supportedCiphers.add(cipher); }
    
    public List<String> getSupportedHashes() { return supportedHashes; }
    public void addSupportedHash(String hash) { this.supportedHashes.add(hash); }
    
    public int getCurrentLoad() { return currentLoad; }
    public void setCurrentLoad(int load) { this.currentLoad = load; }
    
    public int getReliability() { return reliability; }
    public void setReliability(int rel) { this.reliability = rel; }
    
    // ============ UTILITY METHODS ============
    
    /**
     * Checks if this node can handle a route with the given hop count
     */
    public boolean canHandleRoute(int hopCount) {
        return hopCount >= minHops && hopCount <= maxHops;
    }
    
    /**
     * Checks if this node has capacity for more work
     */
    public boolean hasCapacity() {
        return currentLoad < 90;
    }
    
    /**
     * Checks if this node supports a specific cipher
     */
    public boolean supportsCipher(String cipher) {
        return supportedCiphers.contains(cipher);
    }
    
    @Override
    public String toString() {
        return String.format(
            "NodeCapabilities{entry=%s, mix=%s, exit=%s, hops=%d-%d, load=%d%%, rel=%d%%}",
            canActAsEntry, canActAsMix, canActAsExit, 
            minHops, maxHops, currentLoad, reliability
        );
    }
}