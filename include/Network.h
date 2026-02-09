#pragma once
#include <string>

class Network
{
public:
    static void startServer(int port);
    static void registerNode(const std::string &ip, int port, const std::string &nodeId);
};
