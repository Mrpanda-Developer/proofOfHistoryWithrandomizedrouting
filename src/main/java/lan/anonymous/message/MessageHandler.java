package lan.anonymous.message;

import lan.anonymous.core.Node;
import lan.anonymous.identity.IdentityManager;
import lan.anonymous.peer.NetworkPeer;
import lan.anonymous.poh.PoHRecorder;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * MessageHandler processes incoming and outgoing messages in the anonymous network.
 * It manages:
 * - Message delivery and routing
 * - Message queuing
 * - Read receipts and acknowledgments
 * - Message threading and replies
 * - Integration with PoH for message verification
 * 
 * This class is the main entry point for application-level message handling.
 */
public class MessageHandler {
    
    // ============ FIELDS ============
    
    /** The local node */
    private final Node localNode;
    
    /** Identity manager */
    private final IdentityManager identityManager;
    
    /** PoH recorder for message events */
    private PoHRecorder pohRecorder;
    
    /** Map of message ID to message */
    private final Map<String, PrivateMessage> messages;
    
    /** Map of conversation ID to list of message IDs */
    private final Map<String, List<String>> conversations;
    
    /** Map of pending acknowledgments */
    private final Map<String, PendingAck> pendingAcks;
    
    /** List of message listeners */
    private final List<MessageListener> listeners;
    
    /** Queue for incoming messages */
    private final Queue<PrivateMessage> incomingQueue;
    
    /** Queue for outgoing messages */
    private final Queue<OutgoingMessage> outgoingQueue;
    
    /** Thread for processing message queues */
    private Thread processingThread;
    
    /** Running flag */
    private volatile boolean running;
    
    /** Lock for thread safety */
    private final Object lock;
    
    
    // ============ CONSTRUCTOR ============
    
    /**
     * Creates a new MessageHandler for the specified node.
     * 
     * @param localNode The local node
     * @param identityManager The identity manager
     */
    public MessageHandler(Node localNode, IdentityManager identityManager) {
        this.localNode = localNode;
        this.identityManager = identityManager;
        
        this.messages = new ConcurrentHashMap<>();
        this.conversations = new ConcurrentHashMap<>();
        this.pendingAcks = new ConcurrentHashMap<>();
        this.listeners = new CopyOnWriteArrayList<>();
        this.incomingQueue = new LinkedList<>();
        this.outgoingQueue = new LinkedList<>();
        this.lock = new Object();
        this.running = false;
    }
    
    
    // ============ LIFECYCLE ============
    
    /**
     * Starts the message handler.
     */
    public void start() {
        synchronized (lock) {
            if (running) {
                return;
            }
            running = true;
        }
        
        // Start processing thread
        processingThread = new Thread(this::processMessageQueues);
        processingThread.setDaemon(true);
        processingThread.start();
        
        System.out.println("[MessageHandler] Started");
    }
    
    /**
     * Stops the message handler.
     */
    public void stop() {
        synchronized (lock) {
            running = false;
        }
        
        if (processingThread != null) {
            processingThread.interrupt();
            try {
                processingThread.join(5000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        
        System.out.println("[MessageHandler] Stopped");
    }
    
    /**
     * Sets the PoH recorder for this handler.
     * 
     * @param recorder The PoH recorder
     */
    public void setPoHRecorder(PoHRecorder recorder) {
        this.pohRecorder = recorder;
    }
    
    
    // ============ MESSAGE PROCESSING ============
    
    /**
     * Processes incoming and outgoing message queues.
     */
    private void processMessageQueues() {
        while (running) {
            try {
                // Process incoming messages
                processIncomingQueue();
                
                // Process outgoing messages
                processOutgoingQueue();
                
                // Check for expired acknowledgments
                checkExpiredAcks();
                
                Thread.sleep(100); // Small delay to prevent CPU spinning
                
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                System.err.println("[MessageHandler] Error in processing thread: " + 
                                 e.getMessage());
            }
        }
    }
    
    /**
     * Processes the incoming message queue.
     */
    private void processIncomingQueue() {
        PrivateMessage message;
        
        synchronized (incomingQueue) {
            message = incomingQueue.poll();
        }
        
        if (message != null) {
            handleIncomingMessageInternal(message);
        }
    }
    
    /**
     * Processes the outgoing message queue.
     */
    private void processOutgoingQueue() {
        OutgoingMessage outgoing;
        
        synchronized (outgoingQueue) {
            outgoing = outgoingQueue.poll();
        }
        
        if (outgoing != null) {
            sendMessageInternal(outgoing.getMessage(), outgoing.getRecipient());
        }
    }
    
    
    // ============ INCOMING MESSAGES ============
    
    /**
     * Handles an incoming message from a peer.
     * This is called by the network layer when a message is received.
     * 
     * @param message The received message
     * @param fromPeer The peer that sent the message
     */
    public void handleIncomingMessage(PrivateMessage message, NetworkPeer fromPeer) {
        // Queue for processing
        synchronized (incomingQueue) {
            incomingQueue.offer(message);
        }
        
        // Notify listeners
        notifyMessageReceived(message, fromPeer);
    }
    
    /**
     * Internal method to process an incoming message.
     * 
     * @param message The message to process
     */
    private void handleIncomingMessageInternal(PrivateMessage message) {
        // Store message
        messages.put(message.getMessageId(), message);
        
        // Add to conversation
        String convId = getConversationId(message.getSenderId(), message.getRecipientId());
        conversations.computeIfAbsent(convId, k -> new ArrayList<>()).add(message.getMessageId());
        
        // Handle based on type
        switch (message.getType()) {
            case TEXT:
            case REPLY:
                // Normal message - just store
                break;
                
            case HEARTBEAT:
                // Ignore heartbeats
                break;
                
            case ROUTE_TEST:
                // Handle route test (send response)
                handleRouteTest(message);
                break;
                
            case ACK:
                // Handle acknowledgment
                handleAcknowledgment(message);
                break;
                
            case READ_RECEIPT:
                // Handle read receipt
                handleReadReceipt(message);
                break;
                
            case TYPING:
                // Handle typing indicator
                handleTypingIndicator(message);
                break;
                
            case ERROR:
                // Handle error message
                handleErrorMessage(message);
                break;
        }
        
        // Record in PoH
        if (pohRecorder != null) {
            try {
                pohRecorder.recordMessageReceived(
                    message.getMessageId(),
                    message.getRecipientId()
                );
            } catch (Exception e) {
                System.err.println("[MessageHandler] Failed to record in PoH: " + e.getMessage());
            }
        }
    }
    
    
    // ============ OUTGOING MESSAGES ============
    
    /**
     * Sends a message to a recipient.
     * The message will be queued and sent asynchronously.
     * 
     * @param message The message to send
     * @param recipient The recipient peer
     */
    public void sendMessage(PrivateMessage message, NetworkPeer recipient) {
        // Queue for sending
        synchronized (outgoingQueue) {
            outgoingQueue.offer(new OutgoingMessage(message, recipient));
        }
        
        // Store locally
        messages.put(message.getMessageId(), message);
        
        // Add to conversation
        String convId = getConversationId(message.getSenderId(), message.getRecipientId());
        conversations.computeIfAbsent(convId, k -> new ArrayList<>()).add(message.getMessageId());
        
        // Create pending acknowledgment
        PendingAck ack = new PendingAck(
            message.getMessageId(),
            recipient,
            System.currentTimeMillis()
        );
        pendingAcks.put(message.getMessageId(), ack);
        
        // Notify listeners
        notifyMessageSent(message, recipient);
        
        // Record in PoH
        if (pohRecorder != null) {
            try {
                pohRecorder.recordMessageSent(
                    message.getMessageId(),
                    message.getSenderId(),
                    message.getRecipientId()
                );
            } catch (Exception e) {
                System.err.println("[MessageHandler] Failed to record in PoH: " + e.getMessage());
            }
        }
    }
    
    /**
     * Internal method to actually send a message.
     * 
     * @param message The message to send
     * @param recipient The recipient peer
     */
    private void sendMessageInternal(PrivateMessage message, NetworkPeer recipient) {
        // This would interface with TransportRouter to actually send
        // For now, just simulate
        System.out.println("[MessageHandler] Sending message to " + 
                         recipient.getDisplayName() + ": " + message.getMessageId());
        
        // In real implementation, this would call transportRouter.sendMessage()
    }
    
    
    // ============ SPECIAL MESSAGE HANDLERS ============
    
    /**
     * Handles a route test message by sending a response.
     * 
     * @param message The route test message
     */
    private void handleRouteTest(PrivateMessage message) {
        PrivateMessage response = PrivateMessage.createSystemMessage(
            message.getSenderId(),
            "ROUTE_TEST_RESPONSE"
        );
        response.setType(MessageType.ROUTE_TEST_RESPONSE);
        
        // Find sender peer
        NetworkPeer sender = findPeerByAnonymousId(message.getSenderId());
        if (sender != null) {
            sendMessage(response, sender);
        }
    }
    
    /**
     * Handles an acknowledgment message.
     * 
     * @param message The acknowledgment
     */
    private void handleAcknowledgment(PrivateMessage message) {
        String ackedMessageId = message.getReplyToId();
        if (ackedMessageId != null) {
            pendingAcks.remove(ackedMessageId);
        }
    }
    
    /**
     * Handles a read receipt.
     * 
     * @param message The read receipt
     */
    private void handleReadReceipt(PrivateMessage message) {
        String readMessageId = message.getReplyToId();
        PrivateMessage original = getMessage(readMessageId);
        if (original != null) {
            original.markAsRead();
        }
    }
    
    /**
     * Handles a typing indicator.
     * 
     * @param message The typing indicator
     */
    private void handleTypingIndicator(PrivateMessage message) {
        // Notify listeners that user is typing
        notifyTypingIndicator(message.getSenderId(), message.getRecipientId());
    }
    
    /**
     * Handles an error message.
     * 
     * @param message The error message
     */
    private void handleErrorMessage(PrivateMessage message) {
        System.err.println("[MessageHandler] Received error: " + message.getContentAsString());
    }
    
    
    // ============ MESSAGE RETRIEVAL ============
    
    /**
     * Gets a message by its ID.
     * 
     * @param messageId The message ID
     * @return The message, or null if not found
     */
    public PrivateMessage getMessage(String messageId) {
        return messages.get(messageId);
    }
    
    /**
     * Gets all messages in a conversation.
     * 
     * @param participant1 First participant's anonymous ID
     * @param participant2 Second participant's anonymous ID
     * @return List of messages in the conversation
     */
    public List<PrivateMessage> getConversation(String participant1, String participant2) {
        String convId = getConversationId(participant1, participant2);
        List<String> messageIds = conversations.get(convId);
        
        if (messageIds == null) {
            return new ArrayList<>();
        }
        
        List<PrivateMessage> result = new ArrayList<>();
        for (String msgId : messageIds) {
            PrivateMessage msg = messages.get(msgId);
            if (msg != null) {
                result.add(msg);
            }
        }
        
        // Sort by timestamp
        result.sort(Comparator.comparingLong(PrivateMessage::getTimestamp));
        
        return result;
    }
    
    /**
     * Gets all unread messages for a user.
     * 
     * @param userId The user's anonymous ID
     * @return List of unread messages
     */
    public List<PrivateMessage> getUnreadMessages(String userId) {
        List<PrivateMessage> unread = new ArrayList<>();
        
        for (PrivateMessage msg : messages.values()) {
            if (msg.getRecipientId().equals(userId) && !msg.isRead()) {
                unread.add(msg);
            }
        }
        
        return unread;
    }
    
    /**
     * Gets the number of unread messages for a user.
     * 
     * @param userId The user's anonymous ID
     * @return Unread count
     */
    public int getUnreadCount(String userId) {
        int count = 0;
        
        for (PrivateMessage msg : messages.values()) {
            if (msg.getRecipientId().equals(userId) && !msg.isRead()) {
                count++;
            }
        }
        
        return count;
    }
    
    
    // ============ UTILITY METHODS ============
    
    /**
     * Generates a conversation ID from two participant IDs.
     * 
     * @param id1 First participant ID
     * @param id2 Second participant ID
     * @return A canonical conversation ID
     */
    private String getConversationId(String id1, String id2) {
        if (id1.compareTo(id2) < 0) {
            return id1 + ":" + id2;
        } else {
            return id2 + ":" + id1;
        }
    }
    
    /**
     * Finds a peer by their anonymous ID.
     * This would need to query the PeerManager.
     * 
     * @param anonymousId The anonymous ID
     * @return The peer, or null if not found
     */
    private NetworkPeer findPeerByAnonymousId(String anonymousId) {
        // This would be implemented by looking up in PeerManager
        // For now, return null
        return null;
    }
    
    /**
     * Checks for expired pending acknowledgments.
     */
    private void checkExpiredAcks() {
        long now = System.currentTimeMillis();
        long timeout = 30000; // 30 seconds
        
        Iterator<Map.Entry<String, PendingAck>> it = pendingAcks.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, PendingAck> entry = it.next();
            if ((now - entry.getValue().getTimestamp()) > timeout) {
                // Message delivery failed
                System.err.println("[MessageHandler] Message delivery timeout: " + 
                                 entry.getKey());
                it.remove();
                
                // Notify listeners
                notifyMessageFailed(entry.getKey(), entry.getValue().getRecipient());
            }
        }
    }
    
    
    // ============ LISTENER MANAGEMENT ============
    
    /**
     * Adds a message listener.
     * 
     * @param listener The listener to add
     */
    public void addListener(MessageListener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }
    
    /**
     * Removes a message listener.
     * 
     * @param listener The listener to remove
     */
    public void removeListener(MessageListener listener) {
        listeners.remove(listener);
    }
    
    /**
     * Notifies listeners that a message was received.
     * 
     * @param message The received message
     * @param fromPeer The sender
     */
    private void notifyMessageReceived(PrivateMessage message, NetworkPeer fromPeer) {
        for (MessageListener listener : listeners) {
            try {
                listener.onMessageReceived(message, fromPeer);
            } catch (Exception e) {
                System.err.println("[MessageHandler] Listener error: " + e.getMessage());
            }
        }
    }
    
    /**
     * Notifies listeners that a message was sent.
     * 
     * @param message The sent message
     * @param toPeer The recipient
     */
    private void notifyMessageSent(PrivateMessage message, NetworkPeer toPeer) {
        for (MessageListener listener : listeners) {
            try {
                listener.onMessageSent(message, toPeer);
            } catch (Exception e) {
                System.err.println("[MessageHandler] Listener error: " + e.getMessage());
            }
        }
    }
    
    /**
     * Notifies listeners that a message failed to send.
     * 
     * @param messageId The failed message ID
     * @param toPeer The intended recipient
     */
    private void notifyMessageFailed(String messageId, NetworkPeer toPeer) {
        for (MessageListener listener : listeners) {
            try {
                listener.onMessageFailed(messageId, toPeer);
            } catch (Exception e) {
                System.err.println("[MessageHandler] Listener error: " + e.getMessage());
            }
        }
    }
    
    /**
     * Notifies listeners that a user is typing.
     * 
     * @param userId The user who is typing
     * @param conversationWith The conversation partner
     */
    private void notifyTypingIndicator(String userId, String conversationWith) {
        for (MessageListener listener : listeners) {
            try {
                listener.onTypingIndicator(userId, conversationWith);
            } catch (Exception e) {
                System.err.println("[MessageHandler] Listener error: " + e.getMessage());
            }
        }
    }
    
    
    // ============ STATISTICS ============
    
    /**
     * Gets message statistics.
     * 
     * @return Map of statistics
     */
    public Map<String, Object> getStatistics() {
        Map<String, Object> stats = new HashMap<>();
        
        stats.put("total.messages", messages.size());
        stats.put("total.conversations", conversations.size());
        stats.put("pending.acks", pendingAcks.size());
        stats.put("incoming.queue", incomingQueue.size());
        stats.put("outgoing.queue", outgoingQueue.size());
        
        return stats;
    }
    
    
    // ============ INNER CLASSES ============
    
    /**
     * Represents a pending acknowledgment for a sent message.
     */
    private static class PendingAck {
        private final String messageId;
        private final NetworkPeer recipient;
        private final long timestamp;
        
        public PendingAck(String messageId, NetworkPeer recipient, long timestamp) {
            this.messageId = messageId;
            this.recipient = recipient;
            this.timestamp = timestamp;
        }
        
        public String getMessageId() { return messageId; }
        public NetworkPeer getRecipient() { return recipient; }
        public long getTimestamp() { return timestamp; }
    }
    
    /**
     * Represents a message queued for sending.
     */
    private static class OutgoingMessage {
        private final PrivateMessage message;
        private final NetworkPeer recipient;
        
        public OutgoingMessage(PrivateMessage message, NetworkPeer recipient) {
            this.message = message;
            this.recipient = recipient;
        }
        
        public PrivateMessage getMessage() { return message; }
        public NetworkPeer getRecipient() { return recipient; }
    }
    
    /**
     * Interface for message event listeners.
     */
    public interface MessageListener {
        void onMessageReceived(PrivateMessage message, NetworkPeer fromPeer);
        void onMessageSent(PrivateMessage message, NetworkPeer toPeer);
        void onMessageFailed(String messageId, NetworkPeer toPeer);
        void onTypingIndicator(String userId, String conversationWith);
    }
}