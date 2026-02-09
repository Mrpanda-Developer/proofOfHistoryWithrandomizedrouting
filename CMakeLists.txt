cmake_minimum_required(VERSION 3.10)
project(lan_poh_torrent)

set(CMAKE_CXX_STANDARD 17)

find_package(OpenSSL REQUIRED)

include_directories(include)

add_executable(lan_poh
    src/main.cpp
    src/Node.cpp
    src/Network.cpp
    src/ProofOfHistory.cpp
)

target_link_libraries(lan_poh OpenSSL::Crypto)
