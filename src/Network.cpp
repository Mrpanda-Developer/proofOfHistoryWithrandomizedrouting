#include "Network.h"
#include <iostream>
#include <netinet/in.h>
#include <unistd.h>
#include <cstring>

void Network::startServer(int port)
{
    int server_fd = socket(AF_INET, SOCK_STREAM, 0);

    sockaddr_in addr{};
    addr.sin_family = AF_INET;
    addr.sin_addr.s_addr = INADDR_ANY;
    addr.sin_port = htons(port);

    bind(server_fd, (sockaddr *)&addr, sizeof(addr));
    listen(server_fd, 5);

    std::cout << "[SERVER] Listening on port " << port << std::endl;

    while (true)
    {
        int client = accept(server_fd, nullptr, nullptr);
        char buffer[1024] = {0};
        read(client, buffer, 1024);
        std::cout << "[NEW NODE] " << buffer << std::endl;
        close(client);
    }
}

void Network::registerNode(const std::string &ip, int port, const std::string &nodeId)
{
    int sock = socket(AF_INET, SOCK_STREAM, 0);

    sockaddr_in addr{};
    addr.sin_family = AF_INET;
    addr.sin_port = htons(port);
    addr.sin_addr.s_addr = inet_addr(ip.c_str());

    connect(sock, (sockaddr *)&addr, sizeof(addr));
    send(sock, nodeId.c_str(), nodeId.size(), 0);
    close(sock);
}
