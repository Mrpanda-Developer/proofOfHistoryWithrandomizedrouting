package lan.anonymous.poh;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Signature;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Represents a single entry in the Proof of History chain.
 * Each entry contains a hash, previous hash, timestamp, data, and metadata.
 * Entries are immutable once created.
 */
public class PoHEntry implements Serializable {
    
    private static final long serialVersionUID = 1L;
    
    // ============ FIELDS ============
    
    /** Core fields */
    private final byte[] hash;
    private final byte[] previousHash;
    private final long timestamp;
    private final String data;
    private final int sequenceNumber;
    
    /** Metadata fields (can be null) */
    private String nodeId;
    private byte[] signature;
    private String entryType;
    private Map<String, String> metadata;
    
    /** Anonymous entry fields */
    private String commitment;
    private int mixBatchId;
    private long processingTimeMs;
    
    /** Transient fields (not serialized) */
    private transient String hashHex;
    private transient String prevHashHex;
    
    
    // ============ CONSTRUCTORS ============
    
    /**
     * Full constructor with all fields.
     * 
     * @param hash The hash of this entry
     * @param previousHash The hash of the previous entry
     * @param timestamp When this entry was created
     * @param data The data contained in this entry
     * @param sequenceNumber The sequence number in the chain
     * @param nodeId ID of node that created this entry
     */
    public PoHEntry(byte[] hash, byte[] previousHash, long timestamp, 
                   String data, int sequenceNumber, String nodeId) {
        this.hash = hash != null ? hash.clone() : null;
        this.previousHash = previousHash != null ? previousHash.clone() : null;
        this.timestamp = timestamp;
        this.data = data;
        this.sequenceNumber = sequenceNumber;
        this.nodeId = nodeId;
        this.entryType = "STANDARD";
        this.metadata = new HashMap<>();
    }
    
    /**
     * Minimal constructor for basic entries.
     * 
     * @param hash The hash of this entry
     * @param previousHash The hash of the previous entry
     * @param timestamp When this entry was created
     * @param data The data contained in this entry
     * @param sequenceNumber The sequence number in the chain
     */
    public PoHEntry(byte[] hash, byte[] previousHash, long timestamp, 
                   String data, int sequenceNumber) {
        this(hash, previousHash, timestamp, data, sequenceNumber, null);
    }
    
    /**
     * Factory method for creating anonymous entries.
     * 
     * @param hash The hash of this entry
     * @param previousHash The hash of the previous entry
     * @param timestamp When this entry was created
     * @param commitment Commitment hash (instead of actual data)
     * @param sequenceNumber The sequence number in the chain
     * @param nodeId ID of node that created this entry
     * @return A new anonymous entry
     */
    public static PoHEntry createAnonymousEntry(byte[] hash, byte[] previousHash, 
                                               long timestamp, String commitment, 
                                               int sequenceNumber, String nodeId) {
        PoHEntry entry = new PoHEntry(hash, previousHash, timestamp, "[ANONYMOUS]", 
                                      sequenceNumber, nodeId);
        entry.commitment = commitment;
        entry.entryType = "ANONYMOUS";
        return entry;
    }
    
    
    // ============ GETTERS ============
    
    /**
     * @return The hash of this entry
     */
    public byte[] getHash() {
        return hash != null ? hash.clone() : null;
    }
    
    /**
     * @return The hash of the previous entry
     */
    public byte[] getPreviousHash() {
        return previousHash != null ? previousHash.clone() : null;
    }
    
    /**
     * @return The timestamp when this entry was created
     */
    public long getTimestamp() {
        return timestamp;
    }
    
    /**
     * @return The data contained in this entry
     */
    public String getData() {
        return data;
    }
    
    /**
     * @return The sequence number in the chain
     */
    public int getSequenceNumber() {
        return sequenceNumber;
    }
    
    /**
     * @return ID of node that created this entry, or null
     */
    public String getNodeId() {
        return nodeId;
    }
    
    /**
     * @return Digital signature of this entry, or null
     */
    public byte[] getSignature() {
        return signature != null ? signature.clone() : null;
    }
    
    /**
     * @return Type of this entry (STANDARD, ANONYMOUS, etc.)
     */
    public String getEntryType() {
        return entryType;
    }
    
    /**
     * @return Additional metadata map
     */
    public Map<String, String> getMetadata() {
        return metadata != null ? new HashMap<>(metadata) : new HashMap<>();
    }
    
    /**
     * @return Commitment hash for anonymous entries, or null
     */
    public String getCommitment() {
        return commitment;
    }
    
    /**
     * @return Mix batch ID if this was part of a mix batch, or 0
     */
    public int getMixBatchId() {
        return mixBatchId;
    }
    
    /**
     * @return Processing time in milliseconds, or 0
     */
    public long getProcessingTimeMs() {
        return processingTimeMs;
    }
    
    /**
     * @return Hash as hex string (cached)
     */
    public String getHashHex() {
        if (hashHex == null && hash != null) {
            hashHex = ProofOfHistory.bytesToHex(hash);
        }
        return hashHex;
    }
    
    /**
     * @return Previous hash as hex string (cached)
     */
    public String getPrevHashHex() {
        if (prevHashHex == null && previousHash != null) {
            prevHashHex = ProofOfHistory.bytesToHex(previousHash);
        }
        return prevHashHex;
    }
    
    
    // ============ SETTERS ============
    
    /**
     * Sets the node ID.
     * 
     * @param nodeId ID of node that created this entry
     */
    public void setNodeId(String nodeId) {
        this.nodeId = nodeId;
    }
    
    /**
     * Sets the digital signature.
     * 
     * @param signature Signature bytes
     */
    public void setSignature(byte[] signature) {
        this.signature = signature != null ? signature.clone() : null;
    }
    
    /**
     * Sets the entry type.
     * 
     * @param entryType Type string
     */
    public void setEntryType(String entryType) {
        this.entryType = entryType;
    }
    
    /**
     * Adds a metadata key-value pair.
     * 
     * @param key Metadata key
     * @param value Metadata value
     */
    public void addMetadata(String key, String value) {
        if (metadata == null) {
            metadata = new HashMap<>();
        }
        metadata.put(key, value);
    }
    
    /**
     * Sets the mix batch ID.
     * 
     * @param batchId Batch identifier
     */
    public void setMixBatchId(int batchId) {
        this.mixBatchId = batchId;
    }
    
    /**
     * Sets the processing time.
     * 
     * @param timeMs Processing time in milliseconds
     */
    public void setProcessingTimeMs(long timeMs) {
        this.processingTimeMs = timeMs;
    }
    
    
    // ============ VALIDATION METHODS ============
    
    /**
     * Verifies that this entry's hash matches its contents.
     * 
     * @param hashAlgorithm The hash algorithm to use
     * @return true if the hash is valid
     */
    public boolean verifyHash(String hashAlgorithm) {
        try {
            // Recreate hash input
            byte[] previousHash = this.previousHash != null ? this.previousHash : new byte[32];
            
            ByteBuffer buffer = ByteBuffer.allocate(
                previousHash.length + Long.BYTES + 
                data.getBytes(StandardCharsets.UTF_8).length + Integer.BYTES
            );
            
            buffer.put(previousHash);
            buffer.putLong(timestamp);
            buffer.put(data.getBytes(StandardCharsets.UTF_8));
            buffer.putInt(sequenceNumber);
            
            // Calculate expected hash
            MessageDigest digest = MessageDigest.getInstance(hashAlgorithm);
            byte[] expectedHash = digest.digest(buffer.array());
            
            // Compare
            return MessageDigest.isEqual(expectedHash, this.hash);
            
        } catch (Exception e) {
            return false;
        }
    }
    
    /**
     * Verifies the signature on this entry.
     * 
     * @param publicKey The public key to verify with
     * @return true if signature is valid
     */
    public boolean verifySignature(PublicKey publicKey) {
        if (signature == null || publicKey == null) {
            return false;
        }
        
        try {
            Signature sig = Signature.getInstance("SHA256withRSA");
            sig.initVerify(publicKey);
            
            // Sign the hash (or the entire entry data)
            sig.update(hash);
            
            return sig.verify(signature);
            
        } catch (Exception e) {
            return false;
        }
    }
    
    /**
     * Checks if this entry follows from a previous entry.
     * 
     * @param previous The previous entry
     * @return true if this entry correctly follows previous
     */
    public boolean followsFrom(PoHEntry previous) {
        if (previous == null) {
            return isGenesis();
        }
        
        // Check that previous hash matches
        if (!MessageDigest.isEqual(this.previousHash, previous.getHash())) {
            return false;
        }
        
        // Check sequence number
        if (this.sequenceNumber != previous.getSequenceNumber() + 1) {
            return false;
        }
        
        // Check timestamp (must be after previous)
        if (this.timestamp <= previous.getTimestamp()) {
            return false;
        }
        
        return true;
    }
    
    
    // ============ UTILITY METHODS ============
    
    /**
     * Checks if this is a genesis entry (sequence 0 or no previous hash).
     * 
     * @return true if this is a genesis entry
     */
    public boolean isGenesis() {
        return sequenceNumber == 0 || 
               previousHash == null || 
               Arrays.equals(previousHash, new byte[32]);
    }
    
    /**
     * Checks if this is an anonymous entry.
     * 
     * @return true if anonymous
     */
    public boolean isAnonymous() {
        return "ANONYMOUS".equals(entryType) || commitment != null;
    }
    
    /**
     * Gets the age of this entry.
     * 
     * @return Age in milliseconds
     */
    public long getAge() {
        return System.currentTimeMillis() - timestamp;
    }
    
    /**
     * Creates a deep copy of this entry.
     * 
     * @return A new PoHEntry with the same data
     */
    public PoHEntry copy() {
        PoHEntry copy = new PoHEntry(
            this.hash,
            this.previousHash,
            this.timestamp,
            this.data,
            this.sequenceNumber,
            this.nodeId
        );
        
        copy.signature = this.signature != null ? this.signature.clone() : null;
        copy.entryType = this.entryType;
        copy.commitment = this.commitment;
        copy.mixBatchId = this.mixBatchId;
        copy.processingTimeMs = this.processingTimeMs;
        
        if (this.metadata != null) {
            copy.metadata = new HashMap<>(this.metadata);
        }
        
        return copy;
    }
    
    
    // ============ SERIALIZATION ============
    
    /**
     * Serializes this entry to a byte array.
     * 
     * @return Byte array representation
     * @throws IOException if serialization fails
     */
    public byte[] toBytes() throws IOException {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
             ObjectOutputStream oos = new ObjectOutputStream(baos)) {
            
            oos.writeObject(this);
            oos.flush();
            return baos.toByteArray();
        }
    }
    
    /**
     * Deserializes an entry from a byte array.
     * 
     * @param bytes Byte array to deserialize
     * @return The deserialized PoHEntry
     * @throws IOException if deserialization fails
     * @throws ClassNotFoundException if class not found
     */
    public static PoHEntry fromBytes(byte[] bytes) throws IOException, ClassNotFoundException {
        try (ByteArrayInputStream bais = new ByteArrayInputStream(bytes);
             ObjectInputStream ois = new ObjectInputStream(bais)) {
            
            return (PoHEntry) ois.readObject();
        }
    }
    
    
    // ============ OBJECT OVERRIDES ============
    
    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append("PoHEntry{");
        sb.append("seq=").append(sequenceNumber);
        sb.append(", hash=").append(getHashHex());
        sb.append(", prev=").append(getPrevHashHex());
        sb.append(", time=").append(timestamp);
        sb.append(", type=").append(entryType);
        
        if (nodeId != null) {
            sb.append(", node=").append(nodeId);
        }
        
        if (commitment != null) {
            sb.append(", commitment=").append(commitment);
        } else {
            sb.append(", data='").append(data).append("'");
        }
        
        sb.append("}");
        return sb.toString();
    }
    
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        
        PoHEntry entry = (PoHEntry) o;
        
        return timestamp == entry.timestamp &&
               sequenceNumber == entry.sequenceNumber &&
               Arrays.equals(hash, entry.hash) &&
               Arrays.equals(previousHash, entry.previousHash) &&
               Objects.equals(data, entry.data) &&
               Objects.equals(nodeId, entry.nodeId) &&
               Objects.equals(entryType, entry.entryType) &&
               Objects.equals(commitment, entry.commitment);
    }
    
    @Override
    public int hashCode() {
        int result = Arrays.hashCode(hash);
        result = 31 * result + Arrays.hashCode(previousHash);
        result = 31 * result + (int) (timestamp ^ (timestamp >>> 32));
        result = 31 * result + (data != null ? data.hashCode() : 0);
        result = 31 * result + sequenceNumber;
        return result;
    }
}