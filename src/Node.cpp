#include "Node.h"
#include <iostream>

Node::Node(const std::string &id) : nodeId(id) {}

void Node::registerSelf(ProofOfHistory &poh)
{
    PoHEntry entry = poh.addEntry(nodeId);
    std::cout << "[REGISTERED] " << nodeId
              << " | hash=" << entry.hash << std::endl;
}
