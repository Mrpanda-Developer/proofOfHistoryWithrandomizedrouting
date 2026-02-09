#include "ProofOfHistory.h"
#include <openssl/sha.h>
#include <sstream>
#include <iomanip>
#include <ctime>

ProofOfHistory::ProofOfHistory()
{
    chain.push_back({"GENESIS", std::time(nullptr), "GENESIS"});
}

std::string ProofOfHistory::hash(const std::string &input)
{
    unsigned char digest[SHA256_DIGEST_LENGTH];
    SHA256((unsigned char *)input.c_str(), input.size(), digest);

    std::stringstream ss;
    for (int i = 0; i < SHA256_DIGEST_LENGTH; i++)
        ss << std::hex << std::setw(2) << std::setfill('0') << (int)digest[i];

    return ss.str();
}

PoHEntry ProofOfHistory::addEntry(const std::string &nodeId)
{
    long ts = std::time(nullptr);
    std::string input = chain.back().hash + std::to_string(ts) + nodeId;
    PoHEntry entry{hash(input), ts, nodeId};
    chain.push_back(entry);
    return entry;
}

const std::vector<PoHEntry> &ProofOfHistory::getChain() const
{
    return chain;
}
