package lan.anonymous.config;

import java.io.*;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Properties;

/**
 * Configuration manager for the anonymous network.
 * Handles loading, saving, and accessing configuration properties.
 */
public class Configuration {
    
    // ============ CONSTANTS ============
    
    /** Default configuration file name */
    private static final String DEFAULT_CONFIG_FILE = "node.config";
    
    /** Default configuration directory in user's home */
    private static final String CONFIG_DIR = ".lananonymous";
    
    /** Default values */
    private static final int DEFAULT_DISCOVERY_PORT = 8888;
    private static final int DEFAULT_TRANSPORT_PORT = 8889;
    private static final int DEFAULT_API_PORT = 8080;
    private static final String DEFAULT_BROADCAST_ADDRESS = "255.255.255.255";
    private static final int DEFAULT_MIN_HOPS = 3;
    private static final int DEFAULT_MAX_HOPS = 5;
    private static final int DEFAULT_MIN_DELAY = 500;
    private static final int DEFAULT_MAX_DELAY = 3000;
    private static final int DEFAULT_BATCH_SIZE = 10;
    private static final int DEFAULT_CONNECTION_TIMEOUT = 30000;
    private static final int DEFAULT_MAX_CONNECTIONS = 50;
    private static final String DEFAULT_STORAGE_PATH = "./data";
    private static final boolean DEFAULT_DEBUG = false;
    
    
    // ============ FIELDS ============
    
    /** Properties storage */
    private final Properties properties;
    
    /** Configuration file */
    private final File configFile;
    
    /** Flag indicating if config was loaded */
    private boolean loaded;
    
    
    // ============ CONSTRUCTOR ============
    
    /**
     * Creates a new Configuration with the default config file location.
     * 
     * @throws IOException if config file cannot be accessed
     */
    public Configuration() throws IOException {
        this(getDefaultConfigPath());
    }
    
    /**
     * Creates a new Configuration with the specified config file path.
     * 
     * @param configPath Path to the configuration file
     * @throws IOException if config file cannot be accessed
     */
    public Configuration(String configPath) throws IOException {
        this.properties = new Properties();
        this.configFile = new File(configPath);
        this.loaded = false;
        
        // Create parent directories if needed
        File parentDir = configFile.getParentFile();
        if (parentDir != null && !parentDir.exists()) {
            parentDir.mkdirs();
        }
        
        // Load existing config or create default
        if (configFile.exists()) {
            load();
        } else {
            createDefault();
            save();
        }
    }
    
    /**
     * Gets the default configuration file path.
     * 
     * @return Path to default config file in user's home directory
     */
    private static String getDefaultConfigPath() {
        String userHome = System.getProperty("user.home");
        return userHome + File.separator + CONFIG_DIR + File.separator + DEFAULT_CONFIG_FILE;
    }
    
    
    // ============ LOAD/SAVE METHODS ============
    
    /**
     * Loads configuration from file.
     * 
     * @throws IOException if loading fails
     */
    public void load() throws IOException {
        try (FileInputStream fis = new FileInputStream(configFile)) {
            properties.load(fis);
            loaded = true;
        }
    }
    
    /**
     * Saves configuration to file.
     * 
     * @throws IOException if saving fails
     */
    public void save() throws IOException {
        try (FileOutputStream fos = new FileOutputStream(configFile)) {
            properties.store(fos, "LAN Anonymous Node Configuration");
        }
    }
    
    /**
     * Creates default configuration properties.
     */
    private void createDefault() {
        // Node identification
        properties.setProperty("node.name", "AnonymousNode");
        properties.setProperty("node.type", "LIGHT_NODE");
        
        // Network settings
        properties.setProperty("network.discovery.port", String.valueOf(DEFAULT_DISCOVERY_PORT));
        properties.setProperty("network.transport.port", String.valueOf(DEFAULT_TRANSPORT_PORT));
        properties.setProperty("network.broadcast.address", DEFAULT_BROADCAST_ADDRESS);
        properties.setProperty("network.api.port", String.valueOf(DEFAULT_API_PORT));
        
        // Transport settings
        properties.setProperty("transport.min.hops", String.valueOf(DEFAULT_MIN_HOPS));
        properties.setProperty("transport.max.hops", String.valueOf(DEFAULT_MAX_HOPS));
        properties.setProperty("transport.min.delay.ms", String.valueOf(DEFAULT_MIN_DELAY));
        properties.setProperty("transport.max.delay.ms", String.valueOf(DEFAULT_MAX_DELAY));
        properties.setProperty("transport.batch.size", String.valueOf(DEFAULT_BATCH_SIZE));
        properties.setProperty("transport.connection.timeout.ms", String.valueOf(DEFAULT_CONNECTION_TIMEOUT));
        properties.setProperty("transport.max.connections", String.valueOf(DEFAULT_MAX_CONNECTIONS));
        properties.setProperty("transport.padding.enabled", "true");
        properties.setProperty("transport.padding.size", "1024");
        
        // Storage settings
        properties.setProperty("storage.path", DEFAULT_STORAGE_PATH);
        properties.setProperty("storage.max.size.mb", "1000");
        
        // Crypto settings
        properties.setProperty("crypto.ciphers", "AES-256,RSA-2048");
        properties.setProperty("crypto.hashes", "SHA-256");
        properties.setProperty("crypto.min.key.length", "2048");
        
        // Logging
        properties.setProperty("logging.debug", String.valueOf(DEFAULT_DEBUG));
        properties.setProperty("logging.file", "./logs/node.log");
        
        // Performance
        properties.setProperty("thread.pool.size", "10");
        properties.setProperty("scheduler.pool.size", "3");
        
        // PoH settings
        properties.setProperty("poh.enabled", "true");
        properties.setProperty("poh.sync.interval.seconds", "300");
        properties.setProperty("poh.max.chain.length", "10000");
    }
    
    
    // ============ GETTER METHODS ============
    
    /**
     * Gets a string property.
     * 
     * @param key The property key
     * @return The property value, or null if not found
     */
    public String getString(String key) {
        return properties.getProperty(key);
    }
    
    /**
     * Gets a string property with a default value.
     * 
     * @param key The property key
     * @param defaultValue Default value if property not found
     * @return The property value or default
     */
    public String getString(String key, String defaultValue) {
        return properties.getProperty(key, defaultValue);
    }
    
    /**
     * Gets an integer property.
     * 
     * @param key The property key
     * @param defaultValue Default value if property not found or invalid
     * @return The integer value or default
     */
    public int getInt(String key, int defaultValue) {
        String value = properties.getProperty(key);
        if (value == null) return defaultValue;
        
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }
    
    /**
     * Gets a long property.
     * 
     * @param key The property key
     * @param defaultValue Default value if property not found or invalid
     * @return The long value or default
     */
    public long getLong(String key, long defaultValue) {
        String value = properties.getProperty(key);
        if (value == null) return defaultValue;
        
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }
    
    /**
     * Gets a boolean property.
     * 
     * @param key The property key
     * @param defaultValue Default value if property not found
     * @return The boolean value or default
     */
    public boolean getBoolean(String key, boolean defaultValue) {
        String value = properties.getProperty(key);
        if (value == null) return defaultValue;
        
        return Boolean.parseBoolean(value.trim());
    }
    
    /**
     * Gets a list property (comma-separated values).
     * 
     * @param key The property key
     * @return Array of values, empty array if not found
     */
    public String[] getList(String key) {
        String value = properties.getProperty(key);
        if (value == null || value.trim().isEmpty()) {
            return new String[0];
        }
        
        return value.split(",");
    }
    
    
    // ============ CONVENIENCE GETTERS ============
    
    /**
     * Gets the node name.
     */
    public String getNodeName() {
        return getString("node.name", "AnonymousNode");
    }
    
    /**
     * Gets the node type.
     */
    public String getNodeType() {
        return getString("node.type", "LIGHT_NODE");
    }
    
    /**
     * Gets the discovery port.
     */
    public int getDiscoveryPort() {
        return getInt("network.discovery.port", DEFAULT_DISCOVERY_PORT);
    }
    
    /**
     * Gets the transport port.
     */
    public int getTransportPort() {
        return getInt("network.transport.port", DEFAULT_TRANSPORT_PORT);
    }
    
    /**
     * Gets the API port.
     */
    public int getApiPort() {
        return getInt("network.api.port", DEFAULT_API_PORT);
    }
    
    /**
     * Gets the broadcast address.
     */
    public InetAddress getBroadcastAddress() throws UnknownHostException {
        String addr = getString("network.broadcast.address", DEFAULT_BROADCAST_ADDRESS);
        return InetAddress.getByName(addr);
    }
    
    /**
     * Gets the minimum number of hops.
     */
    public int getMinHops() {
        return getInt("transport.min.hops", DEFAULT_MIN_HOPS);
    }
    
    /**
     * Gets the maximum number of hops.
     */
    public int getMaxHops() {
        return getInt("transport.max.hops", DEFAULT_MAX_HOPS);
    }
    
    /**
     * Gets the minimum delay in milliseconds.
     */
    public int getMinDelayMs() {
        return getInt("transport.min.delay.ms", DEFAULT_MIN_DELAY);
    }
    
    /**
     * Gets the maximum delay in milliseconds.
     */
    public int getMaxDelayMs() {
        return getInt("transport.max.delay.ms", DEFAULT_MAX_DELAY);
    }
    
    /**
     * Gets the mix batch size.
     */
    public int getMixBatchSize() {
        return getInt("transport.batch.size", DEFAULT_BATCH_SIZE);
    }
    
    /**
     * Gets the connection timeout in milliseconds.
     */
    public int getConnectionTimeoutMs() {
        return getInt("transport.connection.timeout.ms", DEFAULT_CONNECTION_TIMEOUT);
    }
    
    /**
     * Gets the maximum number of connections.
     */
    public int getMaxConnections() {
        return getInt("transport.max.connections", DEFAULT_MAX_CONNECTIONS);
    }
    
    /**
     * Checks if padding is enabled.
     */
    public boolean isPaddingEnabled() {
        return getBoolean("transport.padding.enabled", true);
    }
    
    /**
     * Gets the padding size in bytes.
     */
    public int getPaddingSize() {
        return getInt("transport.padding.size", 1024);
    }
    
    /**
     * Gets the storage path.
     */
    public String getStoragePath() {
        return getString("storage.path", DEFAULT_STORAGE_PATH);
    }
    
    /**
     * Gets the maximum storage size in MB.
     */
    public int getMaxStorageMB() {
        return getInt("storage.max.size.mb", 1000);
    }
    
    /**
     * Gets the supported ciphers.
     */
    public String[] getSupportedCiphers() {
        return getList("crypto.ciphers");
    }
    
    /**
     * Gets the supported hash algorithms.
     */
    public String[] getSupportedHashes() {
        return getList("crypto.hashes");
    }
    
    /**
     * Gets the minimum key length.
     */
    public int getMinKeyLength() {
        return getInt("crypto.min.key.length", 2048);
    }
    
    /**
     * Checks if debug logging is enabled.
     */
    public boolean isDebugEnabled() {
        return getBoolean("logging.debug", DEFAULT_DEBUG);
    }
    
    /**
     * Gets the log file path.
     */
    public String getLogFile() {
        return getString("logging.file", "./logs/node.log");
    }
    
    /**
     * Gets the thread pool size.
     */
    public int getThreadPoolSize() {
        return getInt("thread.pool.size", 10);
    }
    
    /**
     * Gets the scheduler pool size.
     */
    public int getSchedulerPoolSize() {
        return getInt("scheduler.pool.size", 3);
    }
    
    /**
     * Checks if PoH is enabled.
     */
    public boolean isPoHEnabled() {
        return getBoolean("poh.enabled", true);
    }
    
    /**
     * Gets the PoH sync interval in seconds.
     */
    public int getPoHSyncInterval() {
        return getInt("poh.sync.interval.seconds", 300);
    }
    
    /**
     * Gets the maximum PoH chain length.
     */
    public int getMaxPoHChainLength() {
        return getInt("poh.max.chain.length", 10000);
    }
    
    
    // ============ SETTER METHODS ============
    
    /**
     * Sets a string property.
     * 
     * @param key The property key
     * @param value The property value
     */
    public void set(String key, String value) {
        properties.setProperty(key, value);
    }
    
    /**
     * Sets an integer property.
     * 
     * @param key The property key
     * @param value The property value
     */
    public void set(String key, int value) {
        properties.setProperty(key, String.valueOf(value));
    }
    
    /**
     * Sets a boolean property.
     * 
     * @param key The property key
     * @param value The property value
     */
    public void set(String key, boolean value) {
        properties.setProperty(key, String.valueOf(value));
    }
    
    
    // ============ UTILITY METHODS ============
    
    /**
     * Checks if the configuration has been loaded.
     */
    public boolean isLoaded() {
        return loaded;
    }
    
    /**
     * Gets all properties as a Properties object.
     */
    public Properties getAllProperties() {
        return (Properties) properties.clone();
    }
    
    @Override
    public String toString() {
        return "Configuration{" +
            "file=" + configFile.getAbsolutePath() +
            ", loaded=" + loaded +
            ", properties=" + properties.size() +
            '}';
    }
}