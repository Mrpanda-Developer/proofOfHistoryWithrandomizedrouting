package lan.anonymous.poh;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * Main class for Proof of History implementation.
 * Creates a verifiable timeline of events using sequential hashing.
 * Each entry includes the hash of the previous entry, creating an
 * immutable and verifiable sequence of events.
 */
public class ProofOfHistory {
    
    // ============ FIELDS ============
    
    /** Current state - last hash in the chain */
    private byte[] lastHash;
    
    /** Current state - timestamp of last entry */
    private long lastTimestamp;
    
    /** Current state - next sequence number */
    private final AtomicInteger sequenceNumber;
    
    /** Chain storage - thread-safe list */
    private final List<PoHEntry> chain;
    
    /** Configuration - maximum chain length */
    private final int maxChainLength;
    
    /** Configuration - hash algorithm to use */
    private final String hashAlgorithm;
    
    /** Lock for thread safety */
    private final ReentrantReadWriteLock lock;
    
    /** Genesis data constant */
    private static final String GENESIS_DATA = "GENESIS_BLOCK";
    
    /** Genesis timestamp constant */
    private static final long GENESIS_TIMESTAMP = 0L;
    
    
    // ============ CONSTRUCTORS ============
    
    /**
     * Default constructor - initializes with genesis block using SHA-256.
     */
    public ProofOfHistory() {
        this(10000, "SHA-256");
    }
    
    /**
     * Constructor with custom configuration.
     * 
     * @param maxChainLength Maximum number of entries to keep in chain
     * @param hashAlgorithm Hash algorithm to use (e.g., "SHA-256", "SHA-512")
     */
    public ProofOfHistory(int maxChainLength, String hashAlgorithm) {
        this.maxChainLength = maxChainLength;
        this.hashAlgorithm = hashAlgorithm;
        this.sequenceNumber = new AtomicInteger(0);
        this.chain = new CopyOnWriteArrayList<>();
        this.lock = new ReentrantReadWriteLock();
        
        // Initialize with genesis entry
        initializeGenesis();
    }
    
    
    // ============ PUBLIC METHODS ============
    
    /**
     * Generates the next entry in the PoH chain.
     * 
     * @param data The data to include in this entry
     * @return The newly created PoHEntry
     * @throws Exception if hash generation fails
     */
    public PoHEntry generateNext(String data) throws Exception {
        lock.writeLock().lock();
        try {
            // Get current values
            byte[] prevHash = lastHash.clone();
            long timestamp = System.currentTimeMillis();
            int seq = sequenceNumber.getAndIncrement();
            
            // Create the data for hashing
            byte[] hashInput = combineForHash(prevHash, timestamp, data, seq);
            byte[] hash = calculateHash(hashInput);
            
            // Create entry
            PoHEntry entry = new PoHEntry(hash, prevHash, timestamp, data, seq);
            
            // Update state
            this.lastHash = hash;
            this.lastTimestamp = timestamp;
            
            // Add to chain
            chain.add(entry);
            
            // Trim if needed
            trimChain();
            
            return entry;
            
        } finally {
            lock.writeLock().unlock();
        }
    }
    
    /**
     * Verifies that an entry correctly follows from a previous hash.
     * 
     * @param entry The entry to verify
     * @param previousHash The hash that should precede this entry
     * @return true if the entry is valid
     * @throws Exception if verification fails
     */
    public boolean verify(PoHEntry entry, byte[] previousHash) throws Exception {
        if (entry == null) {
            return false;
        }
        
        // Recreate the hash input
        byte[] hashInput = combineForHash(
            previousHash,
            entry.getTimestamp(),
            entry.getData(),
            entry.getSequenceNumber()
        );
        
        // Calculate expected hash
        byte[] expectedHash = calculateHash(hashInput);
        
        // Compare with entry's hash
        return MessageDigest.isEqual(expectedHash, entry.getHash());
    }
    
    /**
     * Verifies the entire chain from genesis to current.
     * 
     * @return true if the entire chain is valid
     */
    public boolean verifyFullChain() {
        lock.readLock().lock();
        try {
            if (chain.isEmpty()) {
                return true;
            }
            
            // Verify each link in the chain
            for (int i = 1; i < chain.size(); i++) {
                PoHEntry current = chain.get(i);
                PoHEntry previous = chain.get(i - 1);
                
                try {
                    if (!verify(current, previous.getHash())) {
                        return false;
                    }
                } catch (Exception e) {
                    return false;
                }
            }
            
            return true;
            
        } finally {
            lock.readLock().unlock();
        }
    }
    
    /**
     * Gets the current last hash.
     * 
     * @return The hash of the most recent entry
     */
    public byte[] getLastHash() {
        lock.readLock().lock();
        try {
            return lastHash != null ? lastHash.clone() : null;
        } finally {
            lock.readLock().unlock();
        }
    }
    
    /**
     * Gets the current sequence number (next to be used).
     * 
     * @return The sequence number for the next entry
     */
    public int getSequenceNumber() {
        return sequenceNumber.get();
    }
    
    /**
     * Gets a copy of the entire chain.
     * 
     * @return List of all entries
     */
    public List<PoHEntry> getChain() {
        lock.readLock().lock();
        try {
            return new ArrayList<>(chain);
        } finally {
            lock.readLock().unlock();
        }
    }
    
    /**
     * Gets a specific entry by sequence number.
     * 
     * @param sequenceNumber The sequence number to retrieve
     * @return The entry, or null if not found
     */
    public PoHEntry getEntry(int sequenceNumber) {
        lock.readLock().lock();
        try {
            if (sequenceNumber >= 0 && sequenceNumber < chain.size()) {
                return chain.get(sequenceNumber);
            }
            return null;
        } finally {
            lock.readLock().unlock();
        }
    }
    
    /**
     * Gets entries within a time range.
     * 
     * @param startTime Start timestamp (inclusive)
     * @param endTime End timestamp (inclusive)
     * @return List of entries in the time range
     */
    public List<PoHEntry> getEntriesInTimeRange(long startTime, long endTime) {
        lock.readLock().lock();
        try {
            List<PoHEntry> result = new ArrayList<>();
            for (PoHEntry entry : chain) {
                long ts = entry.getTimestamp();
                if (ts >= startTime && ts <= endTime) {
                    result.add(entry);
                }
            }
            return result;
        } finally {
            lock.readLock().unlock();
        }
    }
    
    /**
     * Gets entries since a specific sequence number.
     * 
     * @param sinceSequence Get all entries after this sequence (exclusive)
     * @return List of entries since the given sequence
     */
    public List<PoHEntry> getEntriesSince(int sinceSequence) {
        lock.readLock().lock();
        try {
            if (sinceSequence >= chain.size() - 1) {
                return new ArrayList<>();
            }
            return new ArrayList<>(chain.subList(sinceSequence + 1, chain.size()));
        } finally {
            lock.readLock().unlock();
        }
    }
    
    /**
     * Gets the current chain length.
     * 
     * @return Number of entries in the chain
     */
    public int getChainLength() {
        return chain.size();
    }
    
    /**
     * Gets the timestamp of the most recent entry.
     * 
     * @return Timestamp of latest entry, or 0 if chain is empty
     */
    public long getLatestTimestamp() {
        lock.readLock().lock();
        try {
            if (chain.isEmpty()) {
                return 0;
            }
            return chain.get(chain.size() - 1).getTimestamp();
        } finally {
            lock.readLock().unlock();
        }
    }
    
    /**
     * Checks if the chain is empty.
     * 
     * @return true if no entries exist
     */
    public boolean isEmpty() {
        return chain.isEmpty();
    }
    
    /**
     * Clears the chain and resets to genesis state.
     */
    public void reset() {
        lock.writeLock().lock();
        try {
            chain.clear();
            sequenceNumber.set(0);
            initializeGenesis();
        } finally {
            lock.writeLock().unlock();
        }
    }
    
    
    // ============ PRIVATE HELPER METHODS ============
    
    /**
     * Initializes the chain with a genesis entry.
     */
    private void initializeGenesis() {
        try {
            // Genesis has no previous hash
            byte[] prevHash = new byte[32]; // All zeros
            
            byte[] hashInput = combineForHash(prevHash, GENESIS_TIMESTAMP, GENESIS_DATA, 0);
            byte[] hash = calculateHash(hashInput);
            
            PoHEntry genesis = new PoHEntry(hash, prevHash, GENESIS_TIMESTAMP, GENESIS_DATA, 0);
            
            this.lastHash = hash;
            this.lastTimestamp = GENESIS_TIMESTAMP;
            this.chain.add(genesis);
            this.sequenceNumber.set(1);
            
        } catch (Exception e) {
            throw new RuntimeException("Failed to create genesis block", e);
        }
    }
    
    /**
     * Trims the chain to the maximum length.
     * Removes oldest entries if chain exceeds max length.
     */
    private void trimChain() {
        if (chain.size() > maxChainLength) {
            int toRemove = chain.size() - maxChainLength;
            chain.subList(0, toRemove).clear();
        }
    }
    
    /**
     * Generates a hash from input data.
     * 
     * @param input The data to hash
     * @return The hash bytes
     * @throws Exception if hashing fails
     */
    private byte[] calculateHash(byte[] input) throws Exception {
        try {
            MessageDigest digest = MessageDigest.getInstance(hashAlgorithm);
            return digest.digest(input);
        } catch (NoSuchAlgorithmException e) {
            throw new Exception("Hash algorithm not found: " + hashAlgorithm, e);
        }
    }
    
    /**
     * Combines components into a single byte array for hashing.
     * 
     * @param previousHash Hash of previous entry
     * @param timestamp Current timestamp
     * @param data The data to include
     * @param sequence Current sequence number
     * @return Combined byte array ready for hashing
     */
    private byte[] combineForHash(byte[] previousHash, long timestamp, String data, int sequence) {
        // Convert components to byte arrays
        byte[] timestampBytes = ByteBuffer.allocate(Long.BYTES).putLong(timestamp).array();
        byte[] dataBytes = data.getBytes(StandardCharsets.UTF_8);
        byte[] sequenceBytes = ByteBuffer.allocate(Integer.BYTES).putInt(sequence).array();
        
        // Calculate total size
        int totalSize = previousHash.length + timestampBytes.length + 
                       dataBytes.length + sequenceBytes.length;
        
        // Combine all
        ByteBuffer buffer = ByteBuffer.allocate(totalSize);
        buffer.put(previousHash);
        buffer.put(timestampBytes);
        buffer.put(dataBytes);
        buffer.put(sequenceBytes);
        
        return buffer.array();
    }
    
    /**
     * Converts bytes to hex string (for logging/debugging).
     * 
     * @param bytes Bytes to convert
     * @return Hex string representation
     */
    public static String bytesToHex(byte[] bytes) {
        if (bytes == null) {
            return "null";
        }
        StringBuilder result = new StringBuilder();
        for (byte b : bytes) {
            result.append(String.format("%02x", b));
        }
        return result.toString();
    }
}