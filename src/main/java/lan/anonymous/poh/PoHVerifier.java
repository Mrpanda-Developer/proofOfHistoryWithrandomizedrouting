package lan.anonymous.poh;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.util.*;

/**
 * Verifies the integrity and consistency of Proof of History chains.
 * Can validate entire chains, specific ranges, or find anomalies.
 * Provides detailed reporting on verification results.
 */
public class PoHVerifier {
    
    // ============ FIELDS ============
    
    /** The chain to verify */
    private final List<PoHEntry> chain;
    
    /** Verification results cache */
    private final Map<Integer, Boolean> verificationResults;
    
    /** List of issues found during verification */
    private final List<VerificationIssue> issues;
    
    /** Configuration */
    private boolean strictMode;
    private int maxTimeDriftMs;
    private final String hashAlgorithm;
    
    /** Hash cache */
    private final Map<Integer, byte[]> computedHashes;
    
    /** Statistics */
    private int validCount;
    private int invalidCount;
    private long verificationTimeMs;
    
    
    // ============ CONSTRUCTORS ============
    
    /**
     * Constructor with chain to verify.
     * Uses default settings: SHA-256, strict mode true, max drift 1000ms.
     * 
     * @param chain The chain to verify
     */
    public PoHVerifier(List<PoHEntry> chain) {
        this(chain, "SHA-256", true, 1000);
    }
    
    /**
     * Constructor with configuration.
     * 
     * @param chain The chain to verify
     * @param hashAlgorithm Hash algorithm to use
     * @param strictMode Enable strict verification
     * @param maxTimeDriftMs Maximum allowed timestamp drift
     */
    public PoHVerifier(List<PoHEntry> chain, String hashAlgorithm, 
                      boolean strictMode, int maxTimeDriftMs) {
        this.chain = chain != null ? new ArrayList<>(chain) : new ArrayList<>();
        this.hashAlgorithm = hashAlgorithm;
        this.strictMode = strictMode;
        this.maxTimeDriftMs = maxTimeDriftMs;
        
        this.verificationResults = new HashMap<>();
        this.issues = new ArrayList<>();
        this.computedHashes = new HashMap<>();
        
        this.validCount = 0;
        this.invalidCount = 0;
    }
    
    
    // ============ VERIFICATION METHODS ============
    
    /**
     * Verifies the entire chain from genesis to last entry.
     * 
     * @return true if entire chain is valid
     */
    public boolean verifyFullChain() {
        long startTime = System.currentTimeMillis();
        
        issues.clear();
        verificationResults.clear();
        computedHashes.clear();
        
        if (chain.isEmpty()) {
            addIssue(0, IssueType.EMPTY_CHAIN, "Chain is empty");
            verificationTimeMs = System.currentTimeMillis() - startTime;
            return false;
        }
        
        boolean valid = true;
        
        // Verify each entry
        for (int i = 0; i < chain.size(); i++) {
            boolean entryValid = verifyEntry(i);
            valid = valid && entryValid;
        }
        
        // Additional chain-wide checks
        if (strictMode) {
            valid = valid && verifyTimestampSequence();
            valid = valid && verifySequenceContinuity();
        }
        
        verificationTimeMs = System.currentTimeMillis() - startTime;
        return valid;
    }
    
    /**
     * Verifies a range of entries.
     * 
     * @param startSequence Start sequence (inclusive)
     * @param endSequence End sequence (inclusive)
     * @return true if all entries in range are valid
     */
    public boolean verifyRange(int startSequence, int endSequence) {
        if (startSequence < 0 || endSequence >= chain.size() || startSequence > endSequence) {
            return false;
        }
        
        boolean valid = true;
        for (int i = startSequence; i <= endSequence; i++) {
            valid = valid && verifyEntry(i);
        }
        
        return valid;
    }
    
    /**
     * Verifies a single entry.
     * 
     * @param sequence The sequence number to verify
     * @return true if the entry is valid
     */
    public boolean verifyEntry(int sequence) {
        // Check cache first
        if (verificationResults.containsKey(sequence)) {
            return verificationResults.get(sequence);
        }
        
        if (sequence < 0 || sequence >= chain.size()) {
            addIssue(sequence, IssueType.INVALID_SEQUENCE, 
                    "Sequence number out of range: " + sequence);
            return false;
        }
        
        PoHEntry entry = chain.get(sequence);
        boolean isValid = true;
        
        // Verify hash matches content
        if (!isHashValid(entry)) {
            addIssue(sequence, IssueType.HASH_MISMATCH, 
                    "Hash does not match content");
            isValid = false;
        }
        
        // Verify link to previous entry
        if (sequence > 0) {
            PoHEntry previous = chain.get(sequence - 1);
            if (!isLinkValid(entry, previous)) {
                addIssue(sequence, IssueType.BROKEN_LINK, 
                        "Does not correctly follow previous entry");
                isValid = false;
            }
            
            // Verify timestamp
            if (!isTimestampValid(entry, previous)) {
                addIssue(sequence, IssueType.TIMESTAMP_DRIFT, 
                        String.format("Timestamp drift: %d vs %d", 
                        entry.getTimestamp(), previous.getTimestamp()));
                isValid = false;
            }
        } else {
            // Genesis entry check
            if (!entry.isGenesis()) {
                addIssue(sequence, IssueType.INVALID_GENESIS, 
                        "First entry should be genesis");
                isValid = false;
            }
        }
        
        // Update counters
        if (isValid) {
            validCount++;
        } else {
            invalidCount++;
        }
        
        verificationResults.put(sequence, isValid);
        return isValid;
    }
    
    /**
     * Verifies that timestamps are monotonically increasing.
     * 
     * @return true if timestamp sequence is valid
     */
    public boolean verifyTimestampSequence() {
        boolean valid = true;
        
        for (int i = 1; i < chain.size(); i++) {
            PoHEntry current = chain.get(i);
            PoHEntry previous = chain.get(i - 1);
            
            if (current.getTimestamp() <= previous.getTimestamp()) {
                addIssue(i, IssueType.TIMESTAMP_DRIFT, 
                        String.format("Timestamp not increasing: %d <= %d", 
                        current.getTimestamp(), previous.getTimestamp()));
                valid = false;
            }
        }
        
        return valid;
    }
    
    /**
     * Verifies that hashes are properly chained.
     * 
     * @return true if hash chain is valid
     */
    public boolean verifyHashChain() {
        boolean valid = true;
        
        for (int i = 1; i < chain.size(); i++) {
            PoHEntry current = chain.get(i);
            PoHEntry previous = chain.get(i - 1);
            
            if (!MessageDigest.isEqual(current.getPreviousHash(), previous.getHash())) {
                addIssue(i, IssueType.BROKEN_LINK, 
                        "Previous hash does not match actual previous entry hash");
                valid = false;
            }
        }
        
        return valid;
    }
    
    /**
     * Verifies signatures on all entries (if present).
     * 
     * @param publicKeyMap Map of nodeId -> publicKey for verification
     * @return true if all signatures are valid
     */
    public boolean verifySignatures(Map<String, PublicKey> publicKeyMap) {
        if (publicKeyMap == null || publicKeyMap.isEmpty()) {
            return false;
        }
        
        boolean valid = true;
        
        for (int i = 0; i < chain.size(); i++) {
            PoHEntry entry = chain.get(i);
            
            if (entry.getSignature() != null) {
                String nodeId = entry.getNodeId();
                PublicKey key = publicKeyMap.get(nodeId);
                
                if (key == null) {
                    addIssue(i, IssueType.INVALID_SIGNATURE, 
                            "No public key found for node: " + nodeId);
                    valid = false;
                } else if (!entry.verifySignature(key)) {
                    addIssue(i, IssueType.INVALID_SIGNATURE, 
                            "Signature verification failed");
                    valid = false;
                }
            }
        }
        
        return valid;
    }
    
    /**
     * Verifies that there are no gaps in sequence numbers.
     * 
     * @return true if sequence is contiguous
     */
    public boolean verifySequenceContinuity() {
        boolean valid = true;
        
        for (int i = 0; i < chain.size(); i++) {
            if (chain.get(i).getSequenceNumber() != i) {
                addIssue(i, IssueType.SEQUENCE_GAP, 
                        String.format("Expected sequence %d, found %d", 
                        i, chain.get(i).getSequenceNumber()));
                valid = false;
            }
        }
        
        return valid;
    }
    
    
    // ============ ANOMALY DETECTION ============
    
    /**
     * Finds all anomalies in the chain.
     * 
     * @return List of verification issues
     */
    public List<VerificationIssue> findAnomalies() {
        verifyFullChain();
        return new ArrayList<>(issues);
    }
    
    /**
     * Finds entries with timestamp drift.
     * 
     * @param maxDriftMs Maximum allowed drift
     * @return List of sequences with drift issues
     */
    public List<Integer> findTimestampDrifts(int maxDriftMs) {
        List<Integer> drifts = new ArrayList<>();
        
        for (int i = 1; i < chain.size(); i++) {
            PoHEntry current = chain.get(i);
            PoHEntry previous = chain.get(i - 1);
            
            long drift = current.getTimestamp() - previous.getTimestamp();
            if (drift < 0 || drift > maxDriftMs) {
                drifts.add(i);
            }
        }
        
        return drifts;
    }
    
    /**
     * Finds hash mismatches.
     * 
     * @return List of sequences where hash doesn't match content
     */
    public List<Integer> findHashMismatches() {
        List<Integer> mismatches = new ArrayList<>();
        
        for (int i = 0; i < chain.size(); i++) {
            if (!isHashValid(chain.get(i))) {
                mismatches.add(i);
            }
        }
        
        return mismatches;
    }
    
    /**
     * Finds entries with invalid previous hash references.
     * 
     * @return List of sequences with broken chain links
     */
    public List<Integer> findBrokenLinks() {
        List<Integer> broken = new ArrayList<>();
        
        for (int i = 1; i < chain.size(); i++) {
            PoHEntry current = chain.get(i);
            PoHEntry previous = chain.get(i - 1);
            
            if (!MessageDigest.isEqual(current.getPreviousHash(), previous.getHash())) {
                broken.add(i);
            }
        }
        
        return broken;
    }
    
    /**
     * Finds duplicate entries (same hash).
     * 
     * @return List of duplicate sequences
     */
    public List<List<Integer>> findDuplicates() {
        Map<String, List<Integer>> hashToSequences = new HashMap<>();
        
        for (int i = 0; i < chain.size(); i++) {
            String hashHex = chain.get(i).getHashHex();
            hashToSequences.computeIfAbsent(hashHex, k -> new ArrayList<>()).add(i);
        }
        
        List<List<Integer>> duplicates = new ArrayList<>();
        for (List<Integer> sequences : hashToSequences.values()) {
            if (sequences.size() > 1) {
                duplicates.add(sequences);
            }
        }
        
        return duplicates;
    }
    
    
    // ============ STATISTICS ============
    
    /**
     * Gets verification statistics.
     * 
     * @return Map of statistic names to values
     */
    public Map<String, Object> getStatistics() {
        Map<String, Object> stats = new HashMap<>();
        
        stats.put("totalEntries", chain.size());
        stats.put("validCount", validCount);
        stats.put("invalidCount", invalidCount);
        stats.put("validPercentage", getValidityPercentage());
        stats.put("verificationTimeMs", verificationTimeMs);
        stats.put("issuesFound", issues.size());
        stats.put("strictMode", strictMode);
        stats.put("maxTimeDriftMs", maxTimeDriftMs);
        stats.put("hashAlgorithm", hashAlgorithm);
        
        return stats;
    }
    
    /**
     * Gets the percentage of valid entries.
     * 
     * @return Percentage (0-100)
     */
    public double getValidityPercentage() {
        if (chain.isEmpty()) {
            return 0;
        }
        return (validCount * 100.0) / chain.size();
    }
    
    /**
     * Gets the number of valid entries.
     * 
     * @return Valid count
     */
    public int getValidCount() {
        return validCount;
    }
    
    /**
     * Gets the number of invalid entries.
     * 
     * @return Invalid count
     */
    public int getInvalidCount() {
        return invalidCount;
    }
    
    
    // ============ PRIVATE HELPER METHODS ============
    
    /**
     * Computes the expected hash for an entry.
     * 
     * @param entry The entry
     * @return Expected hash bytes
     */
    private byte[] computeExpectedHash(PoHEntry entry) {
        try {
            byte[] previousHash = entry.getPreviousHash() != null ? 
                                  entry.getPreviousHash() : new byte[32];
            
            ByteBuffer buffer = ByteBuffer.allocate(
                previousHash.length + Long.BYTES + 
                entry.getData().getBytes(StandardCharsets.UTF_8).length + Integer.BYTES
            );
            
            buffer.put(previousHash);
            buffer.putLong(entry.getTimestamp());
            buffer.put(entry.getData().getBytes(StandardCharsets.UTF_8));
            buffer.putInt(entry.getSequenceNumber());
            
            MessageDigest digest = MessageDigest.getInstance(hashAlgorithm);
            return digest.digest(buffer.array());
            
        } catch (Exception e) {
            return null;
        }
    }
    
    /**
     * Checks if an entry's hash matches its content.
     * 
     * @param entry The entry to check
     * @return true if hash is valid
     */
    private boolean isHashValid(PoHEntry entry) {
        byte[] expected = computeExpectedHash(entry);
        return expected != null && MessageDigest.isEqual(expected, entry.getHash());
    }
    
    /**
     * Checks if an entry correctly references its predecessor.
     * 
     * @param entry The entry
     * @param previous The previous entry
     * @return true if reference is valid
     */
    private boolean isLinkValid(PoHEntry entry, PoHEntry previous) {
        return MessageDigest.isEqual(entry.getPreviousHash(), previous.getHash());
    }
    
    /**
     * Checks if timestamp is within allowed bounds.
     * 
     * @param entry The entry
     * @param previous The previous entry
     * @return true if timestamp is valid
     */
    private boolean isTimestampValid(PoHEntry entry, PoHEntry previous) {
        long drift = entry.getTimestamp() - previous.getTimestamp();
        
        if (strictMode) {
            return drift > 0 && drift <= maxTimeDriftMs;
        } else {
            return drift > 0;
        }
    }
    
    /**
     * Adds a verification issue.
     * 
     * @param sequence The sequence number where issue occurred
     * @param type The type of issue
     * @param description Description of the issue
     */
    private void addIssue(int sequence, IssueType type, String description) {
        VerificationIssue issue = new VerificationIssue(
            sequence,
            type,
            description,
            System.currentTimeMillis()
        );
        
        if (sequence >= 0 && sequence < chain.size()) {
            issue.setTimestamp(chain.get(sequence).getTimestamp());
        }
        
        issues.add(issue);
    }
    
    
    // ============ REPORTING ============
    
    /**
     * Generates a detailed verification report.
     * 
     * @return String containing the report
     */
    public String generateReport() {
        StringBuilder sb = new StringBuilder();
        
        sb.append("=== PoH Verification Report ===\n");
        sb.append(String.format("Chain length: %d\n", chain.size()));
        sb.append(String.format("Valid entries: %d (%.2f%%)\n", 
                validCount, getValidityPercentage()));
        sb.append(String.format("Invalid entries: %d\n", invalidCount));
        sb.append(String.format("Issues found: %d\n", issues.size()));
        sb.append(String.format("Verification time: %d ms\n", verificationTimeMs));
        
        if (!issues.isEmpty()) {
            sb.append("\n--- Issues ---\n");
            for (VerificationIssue issue : issues) {
                sb.append(issue.toString()).append("\n");
            }
        }
        
        return sb.toString();
    }
    
    /**
     * Generates a summary report.
     * 
     * @return String containing summary
     */
    public String generateSummary() {
        return String.format("PoH Chain: %d entries, %.2f%% valid, %d issues",
                chain.size(), getValidityPercentage(), issues.size());
    }
    
    /**
     * Exports issues to JSON.
     * 
     * @return JSON string of issues
     */
    public String exportIssuesToJson() {
        StringBuilder sb = new StringBuilder();
        sb.append("{\n");
        sb.append("  \"issues\": [\n");
        
        for (int i = 0; i < issues.size(); i++) {
            VerificationIssue issue = issues.get(i);
            sb.append("    {");
            sb.append("\"sequence\":").append(issue.getSequence()).append(",");
            sb.append("\"type\":\"").append(issue.getType()).append("\",");
            sb.append("\"description\":\"").append(issue.getDescription()).append("\"");
            sb.append("}");
            if (i < issues.size() - 1) {
                sb.append(",");
            }
            sb.append("\n");
        }
        
        sb.append("  ]\n");
        sb.append("}\n");
        
        return sb.toString();
    }
    
    
    // ============ INNER CLASSES ============
    
    /**
     * Represents a verification issue found during chain validation.
     */
    public static class VerificationIssue {
        private final int sequence;
        private final IssueType type;
        private final String description;
        private final long foundAt;
        private long timestamp;
        private Map<String, Object> details;
        
        /**
         * Creates a new verification issue.
         * 
         * @param sequence The sequence number where issue occurred
         * @param type The type of issue
         * @param description Description of the issue
         * @param foundAt When the issue was found
         */
        public VerificationIssue(int sequence, IssueType type, 
                                String description, long foundAt) {
            this.sequence = sequence;
            this.type = type;
            this.description = description;
            this.foundAt = foundAt;
            this.details = new HashMap<>();
        }
        
        // Getters
        public int getSequence() { return sequence; }
        public IssueType getType() { return type; }
        public String getDescription() { return description; }
        public long getFoundAt() { return foundAt; }
        public long getTimestamp() { return timestamp; }
        public Map<String, Object> getDetails() { return details; }
        
        // Setters
        public void setTimestamp(long timestamp) { this.timestamp = timestamp; }
        public void addDetail(String key, Object value) { details.put(key, value); }
        
        @Override
        public String toString() {
            return String.format("[%d] %s: %s", sequence, type, description);
        }
    }
    
    /**
     * Types of verification issues that can be found.
     */
    public enum IssueType {
        HASH_MISMATCH,
        BROKEN_LINK,
        TIMESTAMP_DRIFT,
        INVALID_SIGNATURE,
        DUPLICATE_ENTRY,
        MISSING_ENTRY,
        SEQUENCE_GAP,
        INVALID_GENESIS,
        INVALID_SEQUENCE,
        EMPTY_CHAIN
    }
}