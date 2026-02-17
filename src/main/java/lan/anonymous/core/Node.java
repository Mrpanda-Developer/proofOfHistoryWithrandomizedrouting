package lan.anonymous.core;

public interface Node {
    String getNodeId();
    NodeType getNodeType();
    void start() throws Exception;
    void stop() throws Exception;
    NodeStatus getStatus();
    void registerListener(NodeListener listener);
    void unregisterListener(NodeListener listener);
    NodeCapabilities getCapabilities();
}