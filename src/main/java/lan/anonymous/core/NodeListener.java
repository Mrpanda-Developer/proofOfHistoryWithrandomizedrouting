package lan.anonymous.core;

public interface NodeListener {
    void onNodeStarted(Node node);
    void onNodeStopped(Node node);
    void onNodeError(Node node, Exception error);
    void onMessageReceived(TransportPacket packet);
    void onPeerDiscovered(NetworkPeer peer);
    void onPeerLost(NetworkPeer peer);
    void onTransportRouteCreated(Route route);
}