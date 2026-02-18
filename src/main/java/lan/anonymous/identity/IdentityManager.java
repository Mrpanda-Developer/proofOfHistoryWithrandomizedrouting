package lan.anonymous.identity;

import java.security.*;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * IdentityManager handles the creation and management of anonymous identities
 * within the local network. It manages:
 * - Local user identity (username and anonymous ID)
 * - Cryptographic key pairs for secure communication
 * - Peer identity mappings (anonymous ID -> display name)
 * - Public key storage for discovered peers
 * 
 * This class ensures that users remain anonymous within the LAN while
 * maintaining the ability to have secure, authenticated communication.
 */
public class IdentityManager {
    
    // ============ FIELDS ============
    
    /** Local user's chosen display name (only visible on LAN) */
    private String localUsername;
    
    /** Local user's anonymous ID (format: "anon_" + 8 hex chars) */
    private String anonymousId;
    
    /** Long-term key pair for identity and signing */
    private KeyPair longTermKeyPair;
    
    /** Ephemeral key pair for session-specific encryption */
    private KeyPair ephemeralKeyPair;
    
    /** Map of anonymous ID to display name for known peers */
    private final Map<String, String> peerNameMap;
    
    /** Map of anonymous ID to public key for known peers */
    private final Map<String, PublicKey> peerKeyMap;
    
    /** Map of anonymous ID to last seen timestamp */
    private final Map<String, Long> peerLastSeen;
    
    /** Lock for thread-safe operations */
    private final Object lock;
    
    /** RSA key size in bits */
    private static final int KEY_SIZE = 2048;
    
    /** Key algorithm */
    private static final String KEY_ALGORITHM = "RSA";
    
    
    // ============ CONSTRUCTOR ============
    
    /**
     * Constructs a new IdentityManager.
     * Generates initial key pairs for the local node.
     * 
     * @throws NoSuchAlgorithmException if RSA is not available
     */
    public IdentityManager() throws NoSuchAlgorithmException {
        this.peerNameMap = new ConcurrentHashMap<>();
        this.peerKeyMap = new ConcurrentHashMap<>();
        this.peerLastSeen = new ConcurrentHashMap<>();
        this.lock = new Object();
        
        // Generate initial key pairs
        generateKeyPairs();
    }
    
    
    // ============ LOCAL IDENTITY METHODS ============
    
    /**
     * Generates a new anonymous identity for the local user.
     * Format: "anon_" + first 8 characters of a random UUID.
     */
    public void generateAnonymousIdentity() {
        synchronized (lock) {
            this.anonymousId = "anon_" + 
                java.util.UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        }
    }
    
    /**
     * Sets the local user's display name.
     * This name is only visible to other peers on the same LAN.
     * 
     * @param username The display name to use
     */
    public void setLocalUsername(String username) {
        synchronized (lock) {
            this.localUsername = username;
        }
    }
    
    /**
     * Gets the local user's anonymous ID.
     * 
     * @return The anonymous ID, or null if not generated
     */
    public String getAnonymousId() {
        return anonymousId;
    }
    
    /**
     * Gets the local user's display name.
     * 
     * @return The display name, or null if not set
     */
    public String getLocalUsername() {
        return localUsername;
    }
    
    /**
     * Gets the local user's long-term public key.
     * 
     * @return The public key
     */
    public PublicKey getPublicKey() {
        return longTermKeyPair != null ? longTermKeyPair.getPublic() : null;
    }
    
    /**
     * Gets the local user's long-term private key.
     * 
     * @return The private key
     */
    public PrivateKey getPrivateKey() {
        return longTermKeyPair != null ? longTermKeyPair.getPrivate() : null;
    }
    
    /**
     * Gets the local user's ephemeral public key for this session.
     * 
     * @return The ephemeral public key
     */
    public PublicKey getEphemeralPublicKey() {
        return ephemeralKeyPair != null ? ephemeralKeyPair.getPublic() : null;
    }
    
    /**
     * Gets the local user's ephemeral private key for this session.
     * 
     * @return The ephemeral private key
     */
    public PrivateKey getEphemeralPrivateKey() {
        return ephemeralKeyPair != null ? ephemeralKeyPair.getPrivate() : null;
    }
    
    
    // ============ PEER MANAGEMENT METHODS ============
    
    /**
     * Registers a peer with their anonymous ID, display name, and public key.
     * 
     * @param anonymousId The peer's anonymous ID
     * @param displayName The peer's display name
     * @param publicKey The peer's public key
     */
    public void registerPeer(String anonymousId, String displayName, PublicKey publicKey) {
        peerNameMap.put(anonymousId, displayName);
        peerKeyMap.put(anonymousId, publicKey);
        peerLastSeen.put(anonymousId, System.currentTimeMillis());
    }
    
    /**
     * Updates the last seen timestamp for a peer.
     * 
     * @param anonymousId The peer's anonymous ID
     */
    public void updatePeerLastSeen(String anonymousId) {
        peerLastSeen.put(anonymousId, System.currentTimeMillis());
    }
    
    /**
     * Removes a peer from all mappings.
     * 
     * @param anonymousId The peer's anonymous ID
     */
    public void removePeer(String anonymousId) {
        peerNameMap.remove(anonymousId);
        peerKeyMap.remove(anonymousId);
        peerLastSeen.remove(anonymousId);
    }
    
    /**
     * Gets the display name for a peer.
     * 
     * @param anonymousId The peer's anonymous ID
     * @return The display name, or "Unknown" if not found
     */
    public String getDisplayNameForPeer(String anonymousId) {
        return peerNameMap.getOrDefault(anonymousId, "Unknown");
    }
    
    /**
     * Gets the public key for a peer.
     * 
     * @param anonymousId The peer's anonymous ID
     * @return The public key, or null if not found
     */
    public PublicKey getPeerPublicKey(String anonymousId) {
        return peerKeyMap.get(anonymousId);
    }
    
    /**
     * Gets the last seen time for a peer.
     * 
     * @param anonymousId The peer's anonymous ID
     * @return The last seen timestamp, or 0 if not found
     */
    public long getPeerLastSeen(String anonymousId) {
        return peerLastSeen.getOrDefault(anonymousId, 0L);
    }
    
    /**
     * Checks if a peer is currently active (seen within last 60 seconds).
     * 
     * @param anonymousId The peer's anonymous ID
     * @return true if the peer was seen within the timeout period
     */
    public boolean isPeerActive(String anonymousId) {
        Long lastSeen = peerLastSeen.get(anonymousId);
        if (lastSeen == null) {
            return false;
        }
        return (System.currentTimeMillis() - lastSeen) < 60000; // 60 seconds timeout
    }
    
    /**
     * Gets all currently known peer anonymous IDs.
     * 
     * @return Set of all peer anonymous IDs
     */
    public java.util.Set<String> getAllPeers() {
        return peerNameMap.keySet();
    }
    
    /**
     * Gets all active peers (seen within last 60 seconds).
     * 
     * @return Set of active peer anonymous IDs
     */
    public java.util.Set<String> getActivePeers() {
        java.util.Set<String> active = new java.util.HashSet<>();
        long now = System.currentTimeMillis();
        
        for (Map.Entry<String, Long> entry : peerLastSeen.entrySet()) {
            if ((now - entry.getValue()) < 60000) {
                active.add(entry.getKey());
            }
        }
        
        return active;
    }
    
    /**
     * Gets the count of known peers.
     * 
     * @return Number of registered peers
     */
    public int getPeerCount() {
        return peerNameMap.size();
    }
    
    
    // ============ CRYPTOGRAPHIC METHODS ============
    
    /**
     * Generates new RSA key pairs for long-term and ephemeral use.
     * 
     * @throws NoSuchAlgorithmException if RSA is not available
     */
    private void generateKeyPairs() throws NoSuchAlgorithmException {
        KeyPairGenerator keyGen = KeyPairGenerator.getInstance(KEY_ALGORITHM);
        keyGen.initialize(KEY_SIZE);
        
        this.longTermKeyPair = keyGen.generateKeyPair();
        this.ephemeralKeyPair = keyGen.generateKeyPair();
    }
    
    /**
     * Refreshes the ephemeral key pair for a new session.
     * 
     * @throws NoSuchAlgorithmException if RSA is not available
     */
    public void refreshEphemeralKeys() throws NoSuchAlgorithmException {
        KeyPairGenerator keyGen = KeyPairGenerator.getInstance(KEY_ALGORITHM);
        keyGen.initialize(KEY_SIZE);
        this.ephemeralKeyPair = keyGen.generateKeyPair();
    }
    
    /**
     * Signs data with the long-term private key.
     * 
     * @param data The data to sign
     * @return The signature bytes
     * @throws Exception if signing fails
     */
    public byte[] signData(byte[] data) throws Exception {
        if (longTermKeyPair == null) {
            throw new IllegalStateException("No private key available for signing");
        }
        
        Signature signature = Signature.getInstance("SHA256withRSA");
        signature.initSign(longTermKeyPair.getPrivate());
        signature.update(data);
        return signature.sign();
    }
    
    /**
     * Verifies a signature with a peer's public key.
     * 
     * @param data The original data
     * @param signature The signature to verify
     * @param publicKey The peer's public key
     * @return true if the signature is valid
     * @throws Exception if verification fails
     */
    public boolean verifySignature(byte[] data, byte[] signature, PublicKey publicKey) 
            throws Exception {
        Signature sig = Signature.getInstance("SHA256withRSA");
        sig.initVerify(publicKey);
        sig.update(data);
        return sig.verify(signature);
    }
    
    
    // ============ SERIALIZATION METHODS ============
    
    /**
     * Exports the public key to a Base64 string for transmission.
     * 
     * @param key The public key to export
     * @return Base64 encoded string
     */
    public String exportPublicKey(PublicKey key) {
        return Base64.getEncoder().encodeToString(key.getEncoded());
    }
    
    /**
     * Imports a public key from a Base64 string.
     * 
     * @param keyData Base64 encoded key data
     * @return The imported PublicKey
     * @throws Exception if import fails
     */
    public PublicKey importPublicKey(String keyData) throws Exception {
        byte[] keyBytes = Base64.getDecoder().decode(keyData);
        X509EncodedKeySpec spec = new X509EncodedKeySpec(keyBytes);
        KeyFactory keyFactory = KeyFactory.getInstance(KEY_ALGORITHM);
        return keyFactory.generatePublic(spec);
    }
    
    /**
     * Creates a handshake message containing identity information.
     * Format: "IDENTITY|anonymousId|username|publicKey"
     * 
     * @return Handshake message string
     */
    public String createHandshakeMessage() {
        return String.format("IDENTITY|%s|%s|%s",
            anonymousId,
            localUsername,
            exportPublicKey(longTermKeyPair.getPublic())
        );
    }
    
    /**
     * Parses a handshake message and extracts peer information.
     * 
     * @param message The handshake message
     * @return Array of [anonymousId, username, publicKeyString]
     * @throws Exception if parsing fails
     */
    public String[] parseHandshakeMessage(String message) throws Exception {
        if (!message.startsWith("IDENTITY|")) {
            throw new IllegalArgumentException("Invalid handshake message");
        }
        
        String[] parts = message.substring(9).split("\\|", 3);
        if (parts.length != 3) {
            throw new IllegalArgumentException("Malformed handshake message");
        }
        
        return parts;
    }
    
    
    // ============ UTILITY METHODS ============
    
    /**
     * Clears all peer information.
     */
    public void clearAllPeers() {
        peerNameMap.clear();
        peerKeyMap.clear();
        peerLastSeen.clear();
    }
    
    /**
     * Checks if this identity manager has been properly initialized.
     * 
     * @return true if anonymous ID and keys are present
     */
    public boolean isInitialized() {
        return anonymousId != null && 
               longTermKeyPair != null && 
               ephemeralKeyPair != null;
    }
    
    /**
     * Gets a string representation of this identity manager.
     * 
     * @return String with identity information
     */
    @Override
    public String toString() {
        return String.format("IdentityManager{id='%s', name='%s', peers=%d}",
            anonymousId, localUsername, peerNameMap.size());
    }
}