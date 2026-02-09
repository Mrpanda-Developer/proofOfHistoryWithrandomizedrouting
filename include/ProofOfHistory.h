#pragma once
#include <string>
#include <vector>

struct PoHEntry
{
    std::string hash;
    long timestamp;
    std::string nodeId;
};

class ProofOfHistory
{
public:
    ProofOfHistory();
    PoHEntry addEntry(const std::string &nodeId);
    const std::vector<PoHEntry> &getChain() const;

private:
    std::vector<PoHEntry> chain;
    std::string hash(const std::string &input);
};
