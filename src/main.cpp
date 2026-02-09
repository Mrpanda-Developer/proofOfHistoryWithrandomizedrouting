#include "Network.h"
#include "Node.h"
#include "ProofOfHistory.h"
#include <thread>

int main()
{
    ProofOfHistory poh;

    std::thread server([]()
                       { Network::startServer(8080); });
    // TO DO: Make this Node self-hosting without needing a server
    sleep(1);

    Node node1("NODE_A");
    node1.registerSelf(poh);
    Network::registerNode("127.0.0.1", 8080, "NODE_A");

    server.join();
    return 0;
}
