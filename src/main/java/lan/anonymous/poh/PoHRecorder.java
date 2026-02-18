package lan.anonymous.poh;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.Signature;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Records events and activities into the Proof of History chain.
 * Acts as a bridge between network events and PoH entries.
 * Provides methods for recording different types of events with
 * optional anonymization and signing.
 */
public class PoHRecorder {
    
    // ============ FIELDS ============
    
    /** Core references */
    private final ProofOfHistory poh;
    private final String nodeId;
    private PrivateKey signingKey;
    
    /** Caches and mappings */
    private final Map<String, String> commitments;        // eventId -> commitment
    private final Map<String, Integer> eventToSequence;    // eventId -> sequence number
    private final Map<Integer, String> sequenceToEvent;    // sequence number -> eventId
    private final Map<String, Long> eventTimestamps;       // eventId -> timestamp
    
    /** Statistics */
    private final AtomicLong eventsRecorded;
    private final AtomicLong eventsFailed;
    private final AtomicLong totalProcessingTime;
    
    /** Configuration */
    private boolean signEntries;
    private boolean anonymizeData;
    private int maxCacheSize;
    
    /** Thread safety */
    private final ReentrantLock recordLock;
    
    /** Event type constants */
    public static final String TYPE_MESSAGE_SENT = "MESSAGE_SENT";
    public static final String TYPE_MESSAGE_RECEIVED = "MESSAGE_RECEIVED";
    public static final String TYPE_MIX_EVENT = "MIX_EVENT";
    public static final String TYPE_ROUTE_CREATED = "ROUTE_CREATED";
    public static final String TYPE_PEER_DISCOVERED = "PEER_DISCOVERED";
    public static final String TYPE_PEER_CONNECTED = "PEER_CONNECTED";
    public static final String TYPE_HEARTBEAT = "HEARTBEAT";
    public static final String TYPE_CUSTOM = "CUSTOM";
    public static final String TYPE_ANONYMOUS = "ANONYMOUS";
    
    
    // ============ CONSTRUCTORS ============
    
    /**
     * Main constructor.
     * 
     * @param poh The ProofOfHistory instance to use
     * @param nodeId ID of this node
     */
    public PoHRecorder(ProofOfHistory poh, String nodeId) {
        this.poh = poh;
        this.nodeId = nodeId;
        this.signEntries = false;
        this.anonymizeData = false;
        this.maxCacheSize = 10000;
        
        this.commitments = new ConcurrentHashMap<>();
        this.eventToSequence = new ConcurrentHashMap<>();
        this.sequenceToEvent = new ConcurrentHashMap<>();
        this.eventTimestamps = new ConcurrentHashMap<>();
        
        this.eventsRecorded = new AtomicLong(0);
        this.eventsFailed = new AtomicLong(0);
        this.totalProcessingTime = new AtomicLong(0);
        
        this.recordLock = new ReentrantLock();
    }
    
    /**
     * Constructor with signing capability.
     * 
     * @param poh The ProofOfHistory instance
     * @param nodeId ID of this node
     * @param signingKey Key for signing entries
     */
    public PoHRecorder(ProofOfHistory poh, String nodeId, PrivateKey signingKey) {
        this(poh, nodeId);
        this.signingKey = signingKey;
        this.signEntries = true;
    }
    
    
    // ============ RECORDING METHODS ============
    
    /**
     * Records that a message was sent.
     * 
     * @param messageId ID of the message
     * @param senderId Anonymous ID of sender
     * @param recipientId Anonymous ID of recipient
     * @return The sequence number of the created entry
     * @throws Exception if recording fails
     */
    public int recordMessageSent(String messageId, String senderId, String recipientId) throws Exception {
        String data = String.format("%s|%s|%s|%s", 
            TYPE_MESSAGE_SENT, messageId, senderId, recipientId);
        return recordEvent(TYPE_MESSAGE_SENT, data, messageId);
    }
    
    /**
     * Records that a message was received.
     * 
     * @param messageId ID of the message
     * @param recipientId Anonymous ID of recipient
     * @return The sequence number of the created entry
     * @throws Exception if recording fails
     */
    public int recordMessageReceived(String messageId, String recipientId) throws Exception {
        String data = String.format("%s|%s|%s", 
            TYPE_MESSAGE_RECEIVED, messageId, recipientId);
        return recordEvent(TYPE_MESSAGE_RECEIVED, data, messageId);
    }
    
    /**
     * Records a packet being processed by a mix node.
     * 
     * @param packetId ID of the packet
     * @param mixNodeId ID of the mix node
     * @param batchId ID of the batch (if any)
     * @return The sequence number of the created entry
     * @throws Exception if recording fails
     */
    public int recordMixEvent(String packetId, String mixNodeId, int batchId) throws Exception {
        String data = String.format("%s|%s|%s|%d", 
            TYPE_MIX_EVENT, packetId, mixNodeId, batchId);
        return recordEvent(TYPE_MIX_EVENT, data, packetId);
    }
    
    /**
     * Records that a route was created.
     * 
     * @param routeId ID of the route
     * @param sourceNodeId Source node ID
     * @param hopCount Number of hops
     * @return The sequence number of the created entry
     * @throws Exception if recording fails
     */
    public int recordRouteCreated(String routeId, String sourceNodeId, int hopCount) throws Exception {
        String data = String.format("%s|%s|%s|%d", 
            TYPE_ROUTE_CREATED, routeId, sourceNodeId, hopCount);
        return recordEvent(TYPE_ROUTE_CREATED, data, routeId);
    }
    
    /**
     * Records a peer discovery event.
     * 
     * @param peerId ID of discovered peer
     * @param discoveryMethod How peer was discovered
     * @return The sequence number of the created entry
     * @throws Exception if recording fails
     */
    public int recordPeerDiscovered(String peerId, String discoveryMethod) throws Exception {
        String data = String.format("%s|%s|%s", 
            TYPE_PEER_DISCOVERED, peerId, discoveryMethod);
        return recordEvent(TYPE_PEER_DISCOVERED, data, "peer_" + peerId);
    }
    
    /**
     * Records a peer connection event.
     * 
     * @param peerId ID of peer
     * @param connectionType "incoming" or "outgoing"
     * @return The sequence number of the created entry
     * @throws Exception if recording fails
     */
    public int recordPeerConnected(String peerId, String connectionType) throws Exception {
        String data = String.format("%s|%s|%s", 
            TYPE_PEER_CONNECTED, peerId, connectionType);
        return recordEvent(TYPE_PEER_CONNECTED, data, "conn_" + peerId);
    }
    
    /**
     * Records a heartbeat event.
     * 
     * @return The sequence number of the created entry
     * @throws Exception if recording fails
     */
    public int recordHeartbeat() throws Exception {
        String data = String.format("%s|%s", TYPE_HEARTBEAT, nodeId);
        return recordEvent(TYPE_HEARTBEAT, data, "hb_" + System.currentTimeMillis());
    }
    
    /**
     * Records a custom event.
     * 
     * @param eventType Type of event
     * @param data Event data
     * @return The sequence number of the created entry
     * @throws Exception if recording fails
     */
    public int recordCustomEvent(String eventType, String data) throws Exception {
        String fullData = String.format("%s|%s|%s", TYPE_CUSTOM, eventType, data);
        String eventId = "custom_" + UUID.randomUUID().toString();
        return recordEvent(TYPE_CUSTOM, fullData, eventId);
    }
    
    /**
     * Records an anonymous event (data is hashed, not stored).
     * 
     * @param eventType Type of event
     * @param data Data to hash (not stored directly)
     * @return The sequence number of the created entry
     * @throws Exception if recording fails
     */
    public int recordAnonymousEvent(String eventType, String data) throws Exception {
        String commitment = createCommitment(data);
        String eventId = "anon_" + UUID.randomUUID().toString();
        
        recordLock.lock();
        try {
            long startTime = System.nanoTime();
            
            // Store commitment
            commitments.put(eventId, commitment);
            
            // Create anonymous data string
            String anonData = String.format("%s|%s|%s", 
                TYPE_ANONYMOUS, eventType, commitment);
            
            // Generate PoH entry
            PoHEntry entry = poh.generateNext(anonData);
            entry.setEntryType(TYPE_ANONYMOUS);
            entry.setNodeId(nodeId);
            
            // Sign if enabled
            if (signEntries && signingKey != null) {
                signEntry(entry);
            }
            
            // Store mappings
            int sequence = entry.getSequenceNumber();
            eventToSequence.put(eventId, sequence);
            sequenceToEvent.put(sequence, eventId);
            eventTimestamps.put(eventId, entry.getTimestamp());
            
            // Update stats
            eventsRecorded.incrementAndGet();
            long processingTime = System.nanoTime() - startTime;
            totalProcessingTime.addAndGet(processingTime);
            
            // Cleanup if needed
            cleanupCaches();
            
            return sequence;
            
        } catch (Exception e) {
            eventsFailed.incrementAndGet();
            throw e;
        } finally {
            recordLock.unlock();
        }
    }
    
    
    // ============ PRIVATE RECORDING HELPER ============
    
    /**
     * Core recording method used by all public record methods.
     * 
     * @param type Event type
     * @param data Event data
     * @param eventId Event identifier
     * @return Sequence number
     * @throws Exception if recording fails
     */
    private int recordEvent(String type, String data, String eventId) throws Exception {
        recordLock.lock();
        try {
            long startTime = System.nanoTime();
            
            // Format data based on anonymization setting
            String finalData = anonymizeData ? createCommitment(data) : data;
            
            // Generate PoH entry
            PoHEntry entry = poh.generateNext(finalData);
            entry.setEntryType(type);
            entry.setNodeId(nodeId);
            
            // Add metadata
            entry.addMetadata("eventId", eventId);
            entry.addMetadata("originalType", type);
            
            // Sign if enabled
            if (signEntries && signingKey != null) {
                signEntry(entry);
            }
            
            // Store mappings
            int sequence = entry.getSequenceNumber();
            eventToSequence.put(eventId, sequence);
            sequenceToEvent.put(sequence, eventId);
            eventTimestamps.put(eventId, entry.getTimestamp());
            
            // If anonymized, store commitment
            if (anonymizeData) {
                commitments.put(eventId, finalData);
            }
            
            // Update stats
            eventsRecorded.incrementAndGet();
            long processingTime = System.nanoTime() - startTime;
            totalProcessingTime.addAndGet(processingTime);
            entry.setProcessingTimeMs(processingTime / 1_000_000);
            
            // Cleanup if needed
            cleanupCaches();
            
            return sequence;
            
        } catch (Exception e) {
            eventsFailed.incrementAndGet();
            throw e;
        } finally {
            recordLock.unlock();
        }
    }
    
    
    // ============ QUERY METHODS ============
    
    /**
     * Gets the sequence number for an event.
     * 
     * @param eventId The event ID
     * @return Sequence number, or -1 if not found
     */
    public int getSequenceForEvent(String eventId) {
        Integer seq = eventToSequence.get(eventId);
        return seq != null ? seq : -1;
    }
    
    /**
     * Gets the event ID for a sequence number.
     * 
     * @param sequence The sequence number
     * @return Event ID, or null if not found
     */
    public String getEventForSequence(int sequence) {
        return sequenceToEvent.get(sequence);
    }
    
    /**
     * Gets the commitment for an event.
     * 
     * @param eventId The event ID
     * @return Commitment hash, or null if not found
     */
    public String getCommitment(String eventId) {
        return commitments.get(eventId);
    }
    
    /**
     * Gets the timestamp for an event.
     * 
     * @param eventId The event ID
     * @return Timestamp, or 0 if not found
     */
    public long getEventTimestamp(String eventId) {
        Long ts = eventTimestamps.get(eventId);
        return ts != null ? ts : 0;
    }
    
    /**
     * Verifies that an event was recorded.
     * 
     * @param eventId The event ID
     * @return true if event exists and is verifiable
     */
    public boolean verifyEvent(String eventId) {
        Integer sequence = eventToSequence.get(eventId);
        if (sequence == null) {
            return false;
        }
        
        PoHEntry entry = poh.getEntry(sequence);
        if (entry == null) {
            return false;
        }
        
        // If anonymized, verify commitment
        String commitment = commitments.get(eventId);
        if (commitment != null) {
            return entry.getData().contains(commitment);
        }
        
        return true;
    }
    
    /**
     * Gets all events of a certain type.
     * 
     * @param eventType The event type to filter by
     * @return List of sequence numbers for matching events
     */
    public List<Integer> getEventsByType(String eventType) {
        List<Integer> result = new ArrayList<>();
        List<PoHEntry> chain = poh.getChain();
        
        for (PoHEntry entry : chain) {
            if (eventType.equals(entry.getEntryType())) {
                result.add(entry.getSequenceNumber());
            }
        }
        
        return result;
    }
    
    /**
     * Gets events in a time range.
     * 
     * @param startTime Start timestamp
     * @param endTime End timestamp
     * @return List of sequence numbers in time range
     */
    public List<Integer> getEventsInTimeRange(long startTime, long endTime) {
        List<Integer> result = new ArrayList<>();
        List<PoHEntry> entries = poh.getEntriesInTimeRange(startTime, endTime);
        
        for (PoHEntry entry : entries) {
            result.add(entry.getSequenceNumber());
        }
        
        return result;
    }
    
    
    // ============ STATISTICS ============
    
    /**
     * Gets total number of events recorded.
     * 
     * @return Event count
     */
    public long getTotalEventsRecorded() {
        return eventsRecorded.get();
    }
    
    /**
     * Gets number of failed recordings.
     * 
     * @return Failed count
     */
    public long getFailedRecordings() {
        return eventsFailed.get();
    }
    
    /**
     * Gets recording rate (events per second).
     * 
     * @return Events per second
     */
    public double getRecordingRate() {
        long total = eventsRecorded.get();
        if (total == 0) {
            return 0;
        }
        
        long firstSeq = 0;
        long lastSeq = poh.getChainLength() - 1;
        
        PoHEntry first = poh.getEntry((int) firstSeq);
        PoHEntry last = poh.getEntry((int) lastSeq);
        
        if (first == null || last == null) {
            return 0;
        }
        
        long timeSpan = last.getTimestamp() - first.getTimestamp();
        if (timeSpan <= 0) {
            return total;
        }
        
        return (double) total / (timeSpan / 1000.0);
    }
    
    /**
     * Gets average processing time per event.
     * 
     * @return Average time in nanoseconds
     */
    public double getAverageProcessingTime() {
        long total = eventsRecorded.get();
        if (total == 0) {
            return 0;
        }
        return (double) totalProcessingTime.get() / total;
    }
    
    /**
     * Resets statistics.
     */
    public void resetStatistics() {
        eventsRecorded.set(0);
        eventsFailed.set(0);
        totalProcessingTime.set(0);
    }
    
    
    // ============ PRIVATE HELPER METHODS ============
    
    /**
     * Creates a commitment hash from data.
     * 
     * @param data Data to commit to
     * @return Commitment hash as hex string
     */
    private String createCommitment(String data) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(data.getBytes(StandardCharsets.UTF_8));
            return ProofOfHistory.bytesToHex(hash);
        } catch (Exception e) {
            // Fallback to simple hash
            return Integer.toHexString(data.hashCode());
        }
    }
    
    /**
     * Signs an entry if signing is enabled.
     * 
     * @param entry The entry to sign
     */
    private void signEntry(PoHEntry entry) {
        if (signingKey == null) {
            return;
        }
        
        try {
            Signature sig = Signature.getInstance("SHA256withRSA");
            sig.initSign(signingKey);
            sig.update(entry.getHash());
            
            byte[] signature = sig.sign();
            entry.setSignature(signature);
            
        } catch (Exception e) {
            // Log but don't fail
            System.err.println("Failed to sign entry: " + e.getMessage());
        }
    }
    
    /**
     * Cleans up old entries from caches.
     */
    private void cleanupCaches() {
        if (eventToSequence.size() <= maxCacheSize) {
            return;
        }
        
        // Remove oldest entries
        int toRemove = eventToSequence.size() - maxCacheSize;
        List<String> oldestEvents = new ArrayList<>(eventTimestamps.entrySet().stream()
            .sorted(Map.Entry.comparingByValue())
            .limit(toRemove)
            .map(Map.Entry::getKey)
            .toList());
        
        for (String eventId : oldestEvents) {
            Integer seq = eventToSequence.remove(eventId);
            if (seq != null) {
                sequenceToEvent.remove(seq);
            }
            commitments.remove(eventId);
            eventTimestamps.remove(eventId);
        }
    }
    
    
    // ============ CONFIGURATION ============
    
    /**
     * Enables or disables entry signing.
     * 
     * @param sign true to enable signing
     */
    public void setSignEntries(boolean sign) {
        this.signEntries = sign;
    }
    
    /**
     * Sets the signing key.
     * 
     * @param key The private key to use for signing
     */
    public void setSigningKey(PrivateKey key) {
        this.signingKey = key;
        this.signEntries = (key != null);
    }
    
    /**
     * Enables or disables data anonymization.
     * When enabled, actual data is replaced with commitments.
     * 
     * @param anonymize true to enable anonymization
     */
    public void setAnonymizeData(boolean anonymize) {
        this.anonymizeData = anonymize;
    }
    
    /**
     * Sets the maximum cache size.
     * 
     * @param maxSize Maximum number of events to cache
     */
    public void setMaxCacheSize(int maxSize) {
        this.maxCacheSize = maxSize;
        cleanupCaches();
    }
}