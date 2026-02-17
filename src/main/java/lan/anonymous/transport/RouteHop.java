package lan.anonymous.transport;

import java.net.InetAddress;
import java.io.Serializable;

/**
 * Represents a single hop in a route.
 */
public class RouteHop implements Serializable {
    
    private final String peerId;
    private final InetAddress address;
    private final int port;
    private final byte[] encryptedData;
    
    public RouteHop(String peerId, InetAddress address, int port, byte[] encryptedData) {
        this.peerId = peerId;
        this.address = address;
        this.port = port;
        this.encryptedData = encryptedData;
    }
    
    public String getPeerId() { return peerId; }
    public InetAddress getAddress() { return address; }
    public int getPort() { return port; }
    public byte[] getEncryptedData() { return encryptedData; }
}