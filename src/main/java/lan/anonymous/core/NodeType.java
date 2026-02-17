package lan.anonymous.core;

/**
 * Enum defining the different types of nodes in the network.
 */
public enum NodeType {
    /**
     * Full node: Can act as entry, mix, and exit node
     */
    FULL_NODE,
    
    /**
     * Mix node: Only performs mixing and forwarding
     */
    MIX_NODE,
    
    /**
     * Light node: Client-only, no mixing capabilities
     */
    LIGHT_NODE,
    
    /**
     * Entry node: Specialized in receiving messages from clients
     */
    ENTRY_NODE,
    
    /**
     * Exit node: Specialized in delivering messages to recipients
     */
    EXIT_NODE,
    
    /**
     * Validator node: Only validates the PoH chain
     */
    VALIDATOR_NODE
}