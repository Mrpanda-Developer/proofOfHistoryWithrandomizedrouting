package lan.anonymous.network;

import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * ConnectionPool manages a pool of reusable TCP connections to peers.
 * This improves performance by avoiding the overhead of creating new
 * connections for every message.
 * 
 * Features:
 * - Maximum connection limit
 * - Automatic cleanup of idle connections
 * - Thread-safe connection management
 * - Connection reuse for multiple messages
 * - Connection health checking
 */
public class ConnectionPool {
    
    // ============ FIELDS ============
    
    /** Map of peer ID to connection info */
    private final Map<String, PooledConnection> connections;
    
    /** Maximum number of connections allowed */
    private final int maxConnections;
    
    /** Connection timeout in milliseconds */
    private static final int CONNECTION_TIMEOUT = 30000;
    
    /** Current number of connections */
    private final AtomicInteger connectionCount;
    
    /** Lock for thread safety */
    private final Object lock;
    
    
    // ============ CONSTRUCTOR ============
    
    /**
     * Creates a new connection pool with the specified maximum size.
     * 
     * @param maxConnections Maximum number of concurrent connections
     */
    public ConnectionPool(int maxConnections) {
        this.maxConnections = maxConnections;
        this.connections = new ConcurrentHashMap<>();
        this.connectionCount = new AtomicInteger(0);
        this.lock = new Object();
    }
    
    
    // ============ CONNECTION MANAGEMENT ============
    
    /**
     * Gets a connection to the specified peer.
     * Returns an existing connection if available, or creates a new one.
     * 
     * @param peerId The peer's unique identifier
     * @param address The peer's IP address
     * @param port The peer's port
     * @return A socket connected to the peer
     * @throws IOException if connection fails
     */
    public Socket getConnection(String peerId, InetAddress address, int port) 
            throws IOException {
        
        // Check for existing connection
        PooledConnection existing = connections.get(peerId);
        if (existing != null && existing.isAlive()) {
            existing.updateLastUsed();
            return existing.getSocket();
        }
        
        // Need new connection
        synchronized (lock) {
            // Check again in case another thread created it
            existing = connections.get(peerId);
            if (existing != null && existing.isAlive()) {
                existing.updateLastUsed();
                return existing.getSocket();
            }
            
            // Check if we've reached the limit
            if (connectionCount.get() >= maxConnections) {
                // Try to clean up old connections
                cleanupIdleConnections();
                
                if (connectionCount.get() >= maxConnections) {
                    throw new IOException("Maximum connections reached (" + maxConnections + ")");
                }
            }
            
            // Create new connection
            Socket socket = new Socket(address, port);
            socket.setSoTimeout(CONNECTION_TIMEOUT);
            socket.setTcpNoDelay(true);
            
            PooledConnection pooled = new PooledConnection(peerId, socket);
            connections.put(peerId, pooled);
            connectionCount.incrementAndGet();
            
            return socket;
        }
    }
    
    /**
     * Releases a connection back to the pool.
     * This doesn't actually close the socket, just marks it as available.
     * 
     * @param peerId The peer's identifier
     */
    public void releaseConnection(String peerId) {
        PooledConnection conn = connections.get(peerId);
        if (conn != null) {
            conn.updateLastUsed();
        }
    }
    
    /**
     * Removes a connection from the pool and closes it.
     * 
     * @param peerId The peer's identifier
     */
    public void removeConnection(String peerId) {
        PooledConnection conn = connections.remove(peerId);
        if (conn != null) {
            try {
                conn.getSocket().close();
            } catch (IOException e) {
                // Ignore
            }
            connectionCount.decrementAndGet();
        }
    }
    
    /**
     * Closes all connections and clears the pool.
     */
    public void closeAll() {
        for (String peerId : connections.keySet()) {
            removeConnection(peerId);
        }
    }
    
    
    // ============ CLEANUP ============
    
    /**
     * Cleans up idle connections that haven't been used recently.
     */
    private void cleanupIdleConnections() {
        long now = System.currentTimeMillis();
        long idleThreshold = CONNECTION_TIMEOUT;
        
        for (Map.Entry<String, PooledConnection> entry : connections.entrySet()) {
            PooledConnection conn = entry.getValue();
            if ((now - conn.getLastUsed()) > idleThreshold) {
                removeConnection(entry.getKey());
            }
        }
    }
    
    /**
     * Cleans up all connections to a specific address.
     * 
     * @param address The address to remove
     */
    public void removeConnectionsToAddress(InetAddress address) {
        for (Map.Entry<String, PooledConnection> entry : connections.entrySet()) {
            if (entry.getValue().getSocket().getInetAddress().equals(address)) {
                removeConnection(entry.getKey());
            }
        }
    }
    
    
    // ============ STATISTICS ============
    
    /**
     * Gets the current number of active connections.
     * 
     * @return Connection count
     */
    public int getActiveConnectionCount() {
        return connectionCount.get();
    }
    
    /**
     * Gets the maximum allowed connections.
     * 
     * @return Maximum connections
     */
    public int getMaxConnections() {
        return maxConnections;
    }
    
    /**
     * Checks if a connection exists for a peer.
     * 
     * @param peerId The peer's identifier
     * @return true if a connection exists and is alive
     */
    public boolean hasConnection(String peerId) {
        PooledConnection conn = connections.get(peerId);
        return conn != null && conn.isAlive();
    }
    
    
    // ============ INNER CLASS ============
    
    /**
     * Wrapper class for a pooled connection with metadata.
     */
    private static class PooledConnection {
        private final String peerId;
        private final Socket socket;
        private long lastUsed;
        
        /**
         * Creates a new pooled connection.
         * 
         * @param peerId The peer's identifier
         * @param socket The socket connection
         */
        public PooledConnection(String peerId, Socket socket) {
            this.peerId = peerId;
            this.socket = socket;
            this.lastUsed = System.currentTimeMillis();
        }
        
        /**
         * Gets the peer ID.
         * 
         * @return The peer ID
         */
        public String getPeerId() {
            return peerId;
        }
        
        /**
         * Gets the socket.
         * 
         * @return The socket
         */
        public Socket getSocket() {
            return socket;
        }
        
        /**
         * Gets the last used timestamp.
         * 
         * @return Last used time in milliseconds
         */
        public long getLastUsed() {
            return lastUsed;
        }
        
        /**
         * Updates the last used timestamp to now.
         */
        public void updateLastUsed() {
            this.lastUsed = System.currentTimeMillis();
        }
        
        /**
         * Checks if the connection is still alive.
         * 
         * @return true if the socket is connected and not closed
         */
        public boolean isAlive() {
            return socket != null && 
                   socket.isConnected() && 
                   !socket.isClosed() &&
                   !socket.isInputShutdown() &&
                   !socket.isOutputShutdown();
        }
    }
}