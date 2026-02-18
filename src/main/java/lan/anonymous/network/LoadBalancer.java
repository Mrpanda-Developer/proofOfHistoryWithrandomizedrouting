package lan.anonymous.network;

import lan.anonymous.peer.NetworkPeer;
import lan.anonymous.core.NodeCapabilities;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * LoadBalancer distributes network traffic across available peers
 * to optimize performance and prevent overload. It uses various
 * strategies to select the best peer for a given operation.
 * 
 * Features:
 * - Round-robin selection
 * - Least-loaded selection
 * - Random weighted selection
 * - Peer health tracking
 * - Load metrics
 */
public class LoadBalancer {
    
    // ============ FIELDS ============
    
    /** Map of peer ID to peer information */
    private final Map<String, PeerInfo> peers;
    
    /** Map of peer type to list of peer IDs */
    private final Map<String, List<String>> peersByType;
    
    /** Round-robin counters */
    private final Map<String, AtomicInteger> roundRobinCounters;
    
    /** Random number generator */
    private final Random random;
    
    /** Lock for thread safety */
    private final Object lock;
    
    
    // ============ CONSTRUCTOR ============
    
    /**
     * Creates a new LoadBalancer.
     */
    public LoadBalancer() {
        this.peers = new ConcurrentHashMap<>();
        this.peersByType = new ConcurrentHashMap<>();
        this.roundRobinCounters = new ConcurrentHashMap<>();
        this.random = new Random();
        this.lock = new Object();
        
        // Initialize type maps
        peersByType.put("entry", new ArrayList<>());
        peersByType.put("mix", new ArrayList<>());
        peersByType.put("exit", new ArrayList<>());
        peersByType.put("full", new ArrayList<>());
        peersByType.put("all", new ArrayList<>());
    }
    
    
    // ============ PEER MANAGEMENT ============
    
    /**
     * Adds a peer to the load balancer.
     * 
     * @param peer The peer to add
     */
    public void addPeer(NetworkPeer peer) {
        synchronized (lock) {
            PeerInfo info = new PeerInfo(peer);
            peers.put(peer.getPeerId(), info);
            
            // Add to type maps
            peersByType.get("all").add(peer.getPeerId());
            
            NodeCapabilities caps = peer.getCapabilities();
            if (caps != null) {
                if (caps.canActAsEntry()) {
                    peersByType.get("entry").add(peer.getPeerId());
                }
                if (caps.canActAsMix()) {
                    peersByType.get("mix").add(peer.getPeerId());
                }
                if (caps.canActAsExit()) {
                    peersByType.get("exit").add(peer.getPeerId());
                }
                if (caps.canActAsEntry() && caps.canActAsMix() && caps.canActAsExit()) {
                    peersByType.get("full").add(peer.getPeerId());
                }
            }
            
            // Initialize round-robin counter
            roundRobinCounters.put(peer.getPeerId(), new AtomicInteger(0));
        }
    }
    
    /**
     * Removes a peer from the load balancer.
     * 
     * @param peerId The peer ID to remove
     */
    public void removePeer(String peerId) {
        synchronized (lock) {
            PeerInfo info = peers.remove(peerId);
            if (info != null) {
                // Remove from all type maps
                for (List<String> list : peersByType.values()) {
                    list.remove(peerId);
                }
                
                roundRobinCounters.remove(peerId);
            }
        }
    }
    
    /**
     * Updates the load information for a peer.
     * 
     * @param peerId The peer ID
     * @param currentLoad Current load (0-100)
     * @param responseTime Response time in milliseconds
     */
    public void updatePeerLoad(String peerId, int currentLoad, long responseTime) {
        PeerInfo info = peers.get(peerId);
        if (info != null) {
            info.setCurrentLoad(currentLoad);
            info.addResponseTime(responseTime);
        }
    }
    
    /**
     * Reports a successful operation with a peer.
     * 
     * @param peerId The peer ID
     */
    public void reportSuccess(String peerId) {
        PeerInfo info = peers.get(peerId);
        if (info != null) {
            info.recordSuccess();
        }
    }
    
    /**
     * Reports a failed operation with a peer.
     * 
     * @param peerId The peer ID
     */
    public void reportFailure(String peerId) {
        PeerInfo info = peers.get(peerId);
        if (info != null) {
            info.recordFailure();
        }
    }
    
    
    // ============ SELECTION METHODS ============
    
    /**
     * Selects a peer using round-robin algorithm.
     * 
     * @param type The type of peer needed ("entry", "mix", "exit", "full", "all")
     * @return The selected peer ID, or null if none available
     */
    public String selectRoundRobin(String type) {
        List<String> candidates = peersByType.get(type);
        if (candidates == null || candidates.isEmpty()) {
            return null;
        }
        
        // Filter healthy peers
        List<String> healthy = filterHealthyPeers(candidates);
        if (healthy.isEmpty()) {
            return null;
        }
        
        // Simple round-robin
        int index = (int) (System.currentTimeMillis() % healthy.size());
        return healthy.get(index);
    }
    
    /**
     * Selects the least loaded peer.
     * 
     * @param type The type of peer needed
     * @return The selected peer ID, or null if none available
     */
    public String selectLeastLoaded(String type) {
        List<String> candidates = peersByType.get(type);
        if (candidates == null || candidates.isEmpty()) {
            return null;
        }
        
        String selected = null;
        int minLoad = Integer.MAX_VALUE;
        
        for (String peerId : candidates) {
            PeerInfo info = peers.get(peerId);
            if (info != null && info.isHealthy()) {
                int load = info.getCurrentLoad();
                if (load < minLoad) {
                    minLoad = load;
                    selected = peerId;
                }
            }
        }
        
        return selected;
    }
    
    /**
     * Selects a peer using weighted random based on load and reliability.
     * 
     * @param type The type of peer needed
     * @return The selected peer ID, or null if none available
     */
    public String selectWeightedRandom(String type) {
        List<String> candidates = peersByType.get(type);
        if (candidates == null || candidates.isEmpty()) {
            return null;
        }
        
        // Filter healthy peers
        List<String> healthy = filterHealthyPeers(candidates);
        if (healthy.isEmpty()) {
            return null;
        }
        
        // Calculate weights
        double[] weights = new double[healthy.size()];
        double totalWeight = 0;
        
        for (int i = 0; i < healthy.size(); i++) {
            PeerInfo info = peers.get(healthy.get(i));
            if (info != null) {
                // Weight based on inverse load and reliability
                double loadWeight = 1.0 - (info.getCurrentLoad() / 100.0);
                double reliabilityWeight = info.getReliability() / 100.0;
                weights[i] = loadWeight * reliabilityWeight;
                totalWeight += weights[i];
            }
        }
        
        if (totalWeight <= 0) {
            return healthy.get(random.nextInt(healthy.size()));
        }
        
        // Random selection with weights
        double r = random.nextDouble() * totalWeight;
        double cumulative = 0;
        
        for (int i = 0; i < healthy.size(); i++) {
            cumulative += weights[i];
            if (r <= cumulative) {
                return healthy.get(i);
            }
        }
        
        return healthy.get(healthy.size() - 1);
    }
    
    /**
     * Selects the fastest peer (lowest response time).
     * 
     * @param type The type of peer needed
     * @return The selected peer ID, or null if none available
     */
    public String selectFastest(String type) {
        List<String> candidates = peersByType.get(type);
        if (candidates == null || candidates.isEmpty()) {
            return null;
        }
        
        String selected = null;
        long minTime = Long.MAX_VALUE;
        
        for (String peerId : candidates) {
            PeerInfo info = peers.get(peerId);
            if (info != null && info.isHealthy()) {
                long avgTime = info.getAverageResponseTime();
                if (avgTime < minTime) {
                    minTime = avgTime;
                    selected = peerId;
                }
            }
        }
        
        return selected;
    }
    
    /**
     * Selects the most reliable peer (highest success rate).
     * 
     * @param type The type of peer needed
     * @return The selected peer ID, or null if none available
     */
    public String selectMostReliable(String type) {
        List<String> candidates = peersByType.get(type);
        if (candidates == null || candidates.isEmpty()) {
            return null;
        }
        
        String selected = null;
        double maxReliability = -1;
        
        for (String peerId : candidates) {
            PeerInfo info = peers.get(peerId);
            if (info != null && info.isHealthy()) {
                double rel = info.getReliability();
                if (rel > maxReliability) {
                    maxReliability = rel;
                    selected = peerId;
                }
            }
        }
        
        return selected;
    }
    
    /**
     * Selects multiple peers for a multi-hop route.
     * 
     * @param count Number of peers needed
     * @param type The type of peers needed
     * @return List of selected peer IDs
     */
    public List<String> selectMultiple(int count, String type) {
        List<String> result = new ArrayList<>();
        List<String> candidates = new ArrayList<>(peersByType.getOrDefault(type, new ArrayList<>()));
        
        // Filter healthy peers
        candidates.removeIf(peerId -> {
            PeerInfo info = peers.get(peerId);
            return info == null || !info.isHealthy();
        });
        
        // Shuffle for randomness
        Collections.shuffle(candidates);
        
        // Take up to count
        for (int i = 0; i < Math.min(count, candidates.size()); i++) {
            result.add(candidates.get(i));
        }
        
        return result;
    }
    
    
    // ============ HELPER METHODS ============
    
    /**
     * Filters a list of peer IDs to only include healthy peers.
     * 
     * @param peerIds List of peer IDs to filter
     * @return Filtered list of healthy peer IDs
     */
    private List<String> filterHealthyPeers(List<String> peerIds) {
        List<String> healthy = new ArrayList<>();
        
        for (String peerId : peerIds) {
            PeerInfo info = peers.get(peerId);
            if (info != null && info.isHealthy()) {
                healthy.add(peerId);
            }
        }
        
        return healthy;
    }
    
    
    // ============ STATISTICS ============
    
    /**
     * Gets the number of known peers.
     * 
     * @return Peer count
     */
    public int getKnownPeerCount() {
        return peers.size();
    }
    
    /**
     * Gets the number of healthy peers.
     * 
     * @return Healthy peer count
     */
    public int getHealthyPeerCount() {
        int count = 0;
        for (PeerInfo info : peers.values()) {
            if (info.isHealthy()) {
                count++;
            }
        }
        return count;
    }
    
    /**
     * Gets the average load across all peers.
     * 
     * @return Average load (0-100)
     */
    public double getAverageLoad() {
        if (peers.isEmpty()) {
            return 0;
        }
        
        double total = 0;
        for (PeerInfo info : peers.values()) {
            total += info.getCurrentLoad();
        }
        
        return total / peers.size();
    }
    
    /**
     * Gets statistics for all peers.
     * 
     * @return Map of peer ID to statistics
     */
    public Map<String, Map<String, Object>> getPeerStatistics() {
        Map<String, Map<String, Object>> stats = new HashMap<>();
        
        for (Map.Entry<String, PeerInfo> entry : peers.entrySet()) {
            stats.put(entry.getKey(), entry.getValue().getStatistics());
        }
        
        return stats;
    }
    
    
    // ============ INNER CLASS ============
    
    /**
     * Stores information about a peer for load balancing decisions.
     */
    private static class PeerInfo {
        private final NetworkPeer peer;
        private int currentLoad;
        private final List<Long> responseTimes;
        private int successCount;
        private int failureCount;
        private long lastUpdated;
        
        private static final int MAX_RESPONSE_TIMES = 10;
        private static final int HEALTHY_THRESHOLD = 80; // 80% success rate
        
        /**
         * Creates a new PeerInfo.
         * 
         * @param peer The peer
         */
        public PeerInfo(NetworkPeer peer) {
            this.peer = peer;
            this.currentLoad = 0;
            this.responseTimes = new ArrayList<>();
            this.successCount = 0;
            this.failureCount = 0;
            this.lastUpdated = System.currentTimeMillis();
        }
        
        /**
         * Gets the current load.
         * 
         * @return Load percentage
         */
        public int getCurrentLoad() {
            return currentLoad;
        }
        
        /**
         * Sets the current load.
         * 
         * @param load Load percentage
         */
        public void setCurrentLoad(int load) {
            this.currentLoad = Math.min(100, Math.max(0, load));
            this.lastUpdated = System.currentTimeMillis();
        }
        
        /**
         * Adds a response time measurement.
         * 
         * @param time Response time in milliseconds
         */
        public void addResponseTime(long time) {
            synchronized (responseTimes) {
                responseTimes.add(time);
                if (responseTimes.size() > MAX_RESPONSE_TIMES) {
                    responseTimes.remove(0);
                }
            }
        }
        
        /**
         * Gets the average response time.
         * 
         * @return Average response time, or 0 if no measurements
         */
        public long getAverageResponseTime() {
            synchronized (responseTimes) {
                if (responseTimes.isEmpty()) {
                    return 0;
                }
                long sum = 0;
                for (long time : responseTimes) {
                    sum += time;
                }
                return sum / responseTimes.size();
            }
        }
        
        /**
         * Records a successful operation.
         */
        public void recordSuccess() {
            successCount++;
        }
        
        /**
         * Records a failed operation.
         */
        public void recordFailure() {
            failureCount++;
        }
        
        /**
         * Gets the reliability percentage.
         * 
         * @return Reliability (0-100)
         */
        public double getReliability() {
            int total = successCount + failureCount;
            if (total == 0) {
                return 100.0;
            }
            return (successCount * 100.0) / total;
        }
        
        /**
         * Checks if the peer is healthy.
         * 
         * @return true if healthy
         */
        public boolean isHealthy() {
            return getReliability() >= HEALTHY_THRESHOLD && currentLoad < 90;
        }
        
        /**
         * Gets statistics for this peer.
         * 
         * @return Map of statistics
         */
        public Map<String, Object> getStatistics() {
            Map<String, Object> stats = new HashMap<>();
            stats.put("peerId", peer.getPeerId());
            stats.put("displayName", peer.getDisplayName());
            stats.put("currentLoad", currentLoad);
            stats.put("avgResponseTime", getAverageResponseTime());
            stats.put("reliability", getReliability());
            stats.put("successCount", successCount);
            stats.put("failureCount", failureCount);
            stats.put("healthy", isHealthy());
            stats.put("lastUpdated", lastUpdated);
            return stats;
        }
    }
}