package structure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

public class NodeTest {
    private String word = "node";
    private Node node;

    @BeforeEach
    void setUp() {
        node = new Node(word);
    }

    @Test
    void testNodecreation(){
        assertEquals(word, node.getnodeId());
    }
}
