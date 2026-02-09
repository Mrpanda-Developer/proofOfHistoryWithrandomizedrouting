#pragma once
#include <string>
#include "ProofOfHistory.h"

class Node
{
public:
    Node(const std::string &id);
    void registerSelf(ProofOfHistory &poh);

private:
    std::string nodeId;
};
