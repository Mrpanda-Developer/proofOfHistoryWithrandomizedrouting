package lan.anonymous.core;

/**
 * Enum defining the possible states of a node.
 */
public enum NodeStatus {
    /**
     * Node is starting up, initializing components
     */
    BOOTING,
    
    /**
     * Node is running normally
     */
    RUNNING,
    
    /**
     * Node is synchronizing with the network
     */
    SYNCING,
    
    /**
     * Node is in maintenance mode
     */
    MAINTENANCE,
    
    /**
     * Node encountered an error
     */
    ERROR,
    
    /**
     * Node is shutting down
     */
    STOPPING,
    
    /**
     * Node is stopped
     */
    STOPPED
}