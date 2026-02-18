package lan.anonymous.message;

/**
 * Enum defining the different types of messages in the anonymous network.
 * Each message type may be handled differently by the MessageHandler.
 */
public enum MessageType {
    
    /**
     * Regular text message between users
     */
    TEXT,
    
    /**
     * Reply to a previous message
     */
    REPLY,
    
    /**
     * File transfer message
     */
    FILE,
    
    /**
     * System message (from the network)
     */
    SYSTEM,
    
    /**
     * Heartbeat/keepalive message
     */
    HEARTBEAT,
    
    /**
     * Route test message for measuring latency
     */
    ROUTE_TEST,
    
    /**
     * Route test response
     */
    ROUTE_TEST_RESPONSE,
    
    /**
     * Error message
     */
    ERROR,
    
    /**
     * Acknowledgment message
     */
    ACK,
    
    /**
     * Presence notification (online/offline)
     */
    PRESENCE,
    
    /**
     * Typing indicator
     */
    TYPING,
    
    /**
     * Read receipt
     */
    READ_RECEIPT,
    
    /**
     * Encryption key exchange message
     */
    KEY_EXCHANGE,
    
    /**
     * Control message for network management
     */
    CONTROL
}