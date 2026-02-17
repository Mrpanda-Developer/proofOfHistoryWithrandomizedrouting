package lan.anonymous.core;

import lan.anonymous.peer.NetworkPeer;
import lan.anonymous.message.NodeMessage;

/**
 * Event class for node notifications.
 * Used internally to pass events to listeners.
 */
public class NodeEvent {
    
    /**
     * Types of events that can occur
     */
    public enum EventType {
        STARTED,
        STOPPED,
        ERROR,
        MESSAGE,
        PEER_DISCOVERED,
        PEER_LOST
    }
    
    private final EventType type;
    private final Node node;
    private final Exception error;
    private final NodeMessage message;
    private final NetworkPeer peer;
    
    /**
     * Private constructor, use factory methods instead
     */
    private NodeEvent(EventType type, Node node, Exception error, 
                      NodeMessage message, NetworkPeer peer) {
        this.type = type;
        this.node = node;
        this.error = error;
        this.message = message;
        this.peer = peer;
    }
    
    /**
     * Creates a node started event
     */
    public static NodeEvent started(Node node) {
        return new NodeEvent(EventType.STARTED, node, null, null, null);
    }
    
    /**
     * Creates a node stopped event
     */
    public static NodeEvent stopped(Node node) {
        return new NodeEvent(EventType.STOPPED, node, null, null, null);
    }
    
    /**
     * Creates a node error event
     */
    public static NodeEvent error(Node node, Exception error) {
        return new NodeEvent(EventType.ERROR, node, error, null, null);
    }
    
    /**
     * Creates a message received event
     */
    public static NodeEvent message(Node node, NodeMessage message) {
        return new NodeEvent(EventType.MESSAGE, node, null, message, null);
    }
    
    /**
     * Creates a peer discovered event
     */
    public static NodeEvent peerDiscovered(NetworkPeer peer) {
        return new NodeEvent(EventType.PEER_DISCOVERED, null, null, null, peer);
    }
    
    /**
     * Creates a peer lost event
     */
    public static NodeEvent peerLost(NetworkPeer peer) {
        return new NodeEvent(EventType.PEER_LOST, null, null, null, peer);
    }
    
    // Getters
    public EventType getType() { return type; }
    public Node getNode() { return node; }
    public Exception getError() { return error; }
    public NodeMessage getMessage() { return message; }
    public NetworkPeer getPeer() { return peer; }
}