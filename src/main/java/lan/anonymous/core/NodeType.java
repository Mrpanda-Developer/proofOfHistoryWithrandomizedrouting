package lan.anonymous.core;

public enum NodeType {
    ENTRY_NODE,     // Receives messages from users
    MIX_NODE,       // Does the mixing and forwarding
    EXIT_NODE,      // Delivers messages
    FULL_NODE,      // Has all functionalities
    LIGHT_NODE      // Only basic messaging (no mixing)
}