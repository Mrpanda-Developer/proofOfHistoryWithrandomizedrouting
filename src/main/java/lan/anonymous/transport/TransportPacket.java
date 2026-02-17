package lan.anonymous.transport;

import lan.anonymous.core.Node;
import lan.anonymous.message.NodeMessage;

import java.io.*;
import java.util.Arrays;

/**
 * Represents a packet in the transport layer.
 * Packets are onion-encrypted and contain routing information.
 */
public class TransportPacket {
    
    public enum PacketType {
        MESSAGE,      // Regular message packet
        KEEPALIVE,    // Keep connection alive
        ROUTE_TEST,   // Test route latency
        CONTROL       // Control messages
    }
    
    private final String packetId;
    private final PacketType type;
    private final String senderId;
    private final byte[][] layers;  // Onion layers
    private int currentHop;
    private final int totalHops;
    private final long createdAt;
    private long mixTimestamp;
    
    private TransportPacket(Builder builder) {
        this.packetId = builder.packetId;
        this.type = builder.type;
        this.senderId = builder.senderId;
        this.layers = builder.layers;
        this.currentHop = 0;
        this.totalHops = layers.length;
        this.createdAt = System.currentTimeMillis();
        this.mixTimestamp = 0;
    }
    
    public static TransportPacket createMessage(NodeMessage message, Route route, String senderId) {
        // Create onion layers
        byte[][] layers = route.createOnionLayers(message);
        
        return new Builder()
            .withPacketId(UUID.randomUUID().toString())
            .withType(PacketType.MESSAGE)
            .withSenderId(senderId)
            .withLayers(layers)
            .build();
    }
    
    public static TransportPacket createKeepAlive(String senderId) {
        return new Builder()
            .withPacketId(UUID.randomUUID().toString())
            .withType(PacketType.KEEPALIVE)
            .withSenderId(senderId)
            .withLayers(new byte[0][])
            .build();
    }
    
    public static TransportPacket createRouteTestResponse(String originalId, String senderId) {
        return new Builder()
            .withPacketId(originalId + "-response")
            .withType(PacketType.ROUTE_TEST)
            .withSenderId(senderId)
            .withLayers(new byte[0][])
            .build();
    }
    
    public void peelLayer() {
        if (currentHop < totalHops - 1) {
            currentHop++;
        }
    }
    
    public boolean isAtFinalHop() {
        return currentHop == totalHops - 1;
    }
    
    public boolean isForNode(String nodeId) {
        // Check if this is the final destination
        // Implementation depends on how routing info is encoded
        return isAtFinalHop();
    }
    
    public RouteHop getNextHop() {
        // Extract next hop from current layer
        // Implementation depends on routing protocol
        return null; // Placeholder
    }
    
    public NodeMessage extractMessage(Node node) throws Exception {
        // Decrypt current layer and extract message
        // Implementation depends on encryption scheme
        return null; // Placeholder
    }
    
    public NodeMessage extractFinalMessage() throws Exception {
        // Extract message from innermost layer
        // Implementation depends on encryption scheme
        return null; // Placeholder
    }
    
    public void setMixTimestamp() {
        this.mixTimestamp = System.currentTimeMillis();
    }
    
    public String getPacketId() { return packetId; }
    public PacketType getType() { return type; }
    public String getSenderId() { return senderId; }
    public int getCurrentHop() { return currentHop; }
    public int getTotalHops() { return totalHops; }
    public long getCreatedAt() { return createdAt; }
    public long getMixTimestamp() { return mixTimestamp; }
    
    public byte[] toBytes() throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ObjectOutputStream oos = new ObjectOutputStream(baos);
        oos.writeObject(this);
        return baos.toByteArray();
    }
    
    public static TransportPacket fromBytes(byte[] data) throws IOException, ClassNotFoundException {
        ByteArrayInputStream bais = new ByteArrayInputStream(data);
        ObjectInputStream ois = new ObjectInputStream(bais);
        return (TransportPacket) ois.readObject();
    }
    
    public static class Builder {
        private String packetId;
        private PacketType type;
        private String senderId;
        private byte[][] layers;
        
        public Builder withPacketId(String id) {
            this.packetId = id;
            return this;
        }
        
        public Builder withType(PacketType type) {
            this.type = type;
            return this;
        }
        
        public Builder withSenderId(String id) {
            this.senderId = id;
            return this;
        }
        
        public Builder withLayers(byte[][] layers) {
            this.layers = layers;
            return this;
        }
        
        public TransportPacket build() {
            return new TransportPacket(this);
        }
    }
}