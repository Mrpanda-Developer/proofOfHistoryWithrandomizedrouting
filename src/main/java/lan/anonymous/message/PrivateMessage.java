package lan.anonymous.message;

import java.io.*;
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;

/**
 * Represents a private message in the anonymous network.
 * Messages are end-to-end encrypted and contain metadata for routing
 * and verification. This class handles serialization and deserialization
 * of messages for network transmission.
 */
public class PrivateMessage implements Serializable {
    
    private static final long serialVersionUID = 1L;
    
    // ============ FIELDS ============
    
    /** Unique message identifier */
    private final String messageId;
    
    /** Sender's anonymous ID */
    private final String senderId;
    
    /** Recipient's anonymous ID */
    private final String recipientId;
    
    /** Message content (encrypted) */
    private final byte[] content;
    
    /** Message type */
    private final MessageType type;
    
    /** Timestamp when message was created */
    private final long timestamp;
    
    /** Whether the message has been read */
    private boolean read;
    
    /** Timestamp when message was read */
    private long readTimestamp;
    
    /** Optional reply-to message ID */
    private String replyToId;
    
    /** Optional message subject */
    private String subject;
    
    /** Message priority (0-10, higher = more important) */
    private int priority;
    
    /** Digital signature of the message */
    private byte[] signature;
    
    
    // ============ CONSTRUCTORS ============
    
    /**
     * Creates a new private message.
     * 
     * @param senderId Sender's anonymous ID
     * @param recipientId Recipient's anonymous ID
     * @param content Message content (should be encrypted)
     * @param type Message type
     */
    public PrivateMessage(String senderId, String recipientId, byte[] content, MessageType type) {
        this.messageId = generateMessageId();
        this.senderId = senderId;
        this.recipientId = recipientId;
        this.content = content != null ? content.clone() : new byte[0];
        this.type = type;
        this.timestamp = System.currentTimeMillis();
        this.read = false;
        this.readTimestamp = 0;
        this.priority = 5; // Default medium priority
    }
    
    /**
     * Private constructor for deserialization.
     */
    private PrivateMessage(String messageId, String senderId, String recipientId,
                          byte[] content, MessageType type, long timestamp,
                          boolean read, long readTimestamp, String replyToId,
                          String subject, int priority, byte[] signature) {
        this.messageId = messageId;
        this.senderId = senderId;
        this.recipientId = recipientId;
        this.content = content != null ? content.clone() : new byte[0];
        this.type = type;
        this.timestamp = timestamp;
        this.read = read;
        this.readTimestamp = readTimestamp;
        this.replyToId = replyToId;
        this.subject = subject;
        this.priority = priority;
        this.signature = signature != null ? signature.clone() : null;
    }
    
    
    // ============ FACTORY METHODS ============
    
    /**
     * Creates a text message.
     * 
     * @param senderId Sender's anonymous ID
     * @param recipientId Recipient's anonymous ID
     * @param text Message text (will be encrypted before sending)
     * @return A new PrivateMessage
     */
    public static PrivateMessage createTextMessage(String senderId, String recipientId, String text) {
        return new PrivateMessage(senderId, recipientId, text.getBytes(), MessageType.TEXT);
    }
    
    /**
     * Creates a reply to another message.
     * 
     * @param original The original message being replied to
     * @param text Reply text
     * @return A new PrivateMessage that is a reply
     */
    public static PrivateMessage createReply(PrivateMessage original, String text) {
        PrivateMessage reply = new PrivateMessage(
            original.getRecipientId(), // Swap sender/recipient
            original.getSenderId(),
            text.getBytes(),
            MessageType.REPLY
        );
        reply.setReplyToId(original.getMessageId());
        reply.setSubject("Re: " + (original.getSubject() != null ? original.getSubject() : "Message"));
        return reply;
    }
    
    /**
     * Creates a system message.
     * 
     * @param recipientId Recipient's anonymous ID
     * @param content System message content
     * @return A new system message
     */
    public static PrivateMessage createSystemMessage(String recipientId, String content) {
        PrivateMessage msg = new PrivateMessage(
            "SYSTEM",
            recipientId,
            content.getBytes(),
            MessageType.SYSTEM
        );
        msg.setPriority(10); // Highest priority for system messages
        return msg;
    }
    
    
    // ============ GETTERS ============
    
    /**
     * Gets the message ID.
     * 
     * @return The message ID
     */
    public String getMessageId() {
        return messageId;
    }
    
    /**
     * Gets the sender's anonymous ID.
     * 
     * @return Sender ID
     */
    public String getSenderId() {
        return senderId;
    }
    
    /**
     * Gets the recipient's anonymous ID.
     * 
     * @return Recipient ID
     */
    public String getRecipientId() {
        return recipientId;
    }
    
    /**
     * Gets the message content.
     * 
     * @return Content bytes (encrypted)
     */
    public byte[] getContent() {
        return content != null ? content.clone() : new byte[0];
    }
    
    /**
     * Gets the message content as a string.
     * Note: This assumes the content is text, not binary.
     * 
     * @return Content as string
     */
    public String getContentAsString() {
        return new String(content);
    }
    
    /**
     * Gets the message type.
     * 
     * @return Message type
     */
    public MessageType getType() {
        return type;
    }
    
    /**
     * Gets the creation timestamp.
     * 
     * @return Timestamp in milliseconds
     */
    public long getTimestamp() {
        return timestamp;
    }
    
    /**
     * Checks if the message has been read.
     * 
     * @return true if read
     */
    public boolean isRead() {
        return read;
    }
    
    /**
     * Gets the read timestamp.
     * 
     * @return Read timestamp, or 0 if not read
     */
    public long getReadTimestamp() {
        return readTimestamp;
    }
    
    /**
     * Gets the reply-to message ID.
     * 
     * @return Reply-to ID, or null if not a reply
     */
    public String getReplyToId() {
        return replyToId;
    }
    
    /**
     * Gets the message subject.
     * 
     * @return Subject, or null if none
     */
    public String getSubject() {
        return subject;
    }
    
    /**
     * Gets the message priority.
     * 
     * @return Priority (0-10)
     */
    public int getPriority() {
        return priority;
    }
    
    /**
     * Gets the digital signature.
     * 
     * @return Signature bytes, or null if not signed
     */
    public byte[] getSignature() {
        return signature != null ? signature.clone() : null;
    }
    
    
    // ============ SETTERS ============
    
    /**
     * Marks the message as read.
     */
    public void markAsRead() {
        this.read = true;
        this.readTimestamp = System.currentTimeMillis();
    }
    
    /**
     * Sets the reply-to message ID.
     * 
     * @param replyToId The message ID this is a reply to
     */
    public void setReplyToId(String replyToId) {
        this.replyToId = replyToId;
    }
    
    /**
     * Sets the message subject.
     * 
     * @param subject The subject
     */
    public void setSubject(String subject) {
        this.subject = subject;
    }
    
    /**
     * Sets the message priority.
     * 
     * @param priority Priority (0-10, clamped automatically)
     */
    public void setPriority(int priority) {
        this.priority = Math.min(10, Math.max(0, priority));
    }
    
    /**
     * Sets the digital signature.
     * 
     * @param signature Signature bytes
     */
    public void setSignature(byte[] signature) {
        this.signature = signature != null ? signature.clone() : null;
    }
    
    
    // ============ UTILITY METHODS ============
    
    /**
     * Generates a unique message ID.
     * 
     * @return A unique ID
     */
    private static String generateMessageId() {
        return "msg_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }
    
    /**
     * Gets the age of the message in milliseconds.
     * 
     * @return Age in milliseconds
     */
    public long getAge() {
        return System.currentTimeMillis() - timestamp;
    }
    
    /**
     * Checks if this message is a reply.
     * 
     * @return true if this is a reply
     */
    public boolean isReply() {
        return replyToId != null && !replyToId.isEmpty();
    }
    
    /**
     * Checks if this is a system message.
     * 
     * @return true if system message
     */
    public boolean isSystemMessage() {
        return "SYSTEM".equals(senderId) || type == MessageType.SYSTEM;
    }
    
    
    // ============ SERIALIZATION ============
    
    /**
     * Serializes this message to a byte array.
     * 
     * @return Byte array representation
     * @throws IOException if serialization fails
     */
    public byte[] toBytes() throws IOException {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
             ObjectOutputStream oos = new ObjectOutputStream(baos)) {
            
            oos.writeObject(this);
            oos.flush();
            return baos.toByteArray();
        }
    }
    
    /**
     * Deserializes a message from a byte array.
     * 
     * @param bytes Byte array to deserialize
     * @return The deserialized PrivateMessage
     * @throws IOException if deserialization fails
     * @throws ClassNotFoundException if class not found
     */
    public static PrivateMessage fromBytes(byte[] bytes) throws IOException, ClassNotFoundException {
        try (ByteArrayInputStream bais = new ByteArrayInputStream(bytes);
             ObjectInputStream ois = new ObjectInputStream(bais)) {
            
            return (PrivateMessage) ois.readObject();
        }
    }
    
    
    // ============ OBJECT OVERRIDES ============
    
    @Override
    public String toString() {
        return String.format("PrivateMessage{id='%s', from='%s', to='%s', type=%s, time=%d}",
            messageId, senderId, recipientId, type, timestamp);
    }
    
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        
        PrivateMessage that = (PrivateMessage) o;
        return Objects.equals(messageId, that.messageId);
    }
    
    @Override
    public int hashCode() {
        return Objects.hash(messageId);
    }
}