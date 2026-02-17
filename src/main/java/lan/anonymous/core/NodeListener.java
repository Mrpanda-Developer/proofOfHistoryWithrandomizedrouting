package lan.anonymous.core;

import lan.anonymous.peer.NetworkPeer;
import lan.anonymous.message.NodeMessage;

/**
 * Listener interface for node events.
 * Implement this to receive notifications about node state changes.
 */
public interface NodeListener {
    
    /**
     * Called when the node has successfully started
     * @param node The node that started
     */
    void onNodeStarted(Node node);
    
    /**
     * Called when the node has stopped
     * @param node The node that stopped
     */
    void onNodeStopped(Node node);
    
    /**
     * Called when the node encounters an error
     * @param node The node with the error
     * @param error The error that occurred
     */
    void onNodeError(Node node, Exception error);
    
    /**
     * Called when a message is received
     * @param message The received message
     */
    void onMessageReceived(NodeMessage message);
    
    /**
     * Called when a new peer is discovered
     * @param peer The discovered peer
     */
    void onPeerDiscovered(NetworkPeer peer);
    
    /**
     * Called when a peer is lost (disconnected or timed out)
     * @param peer The lost peer
     */
    void onPeerLost(NetworkPeer peer);
}