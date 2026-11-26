cmake_minimum_required(VERSION 3.22.1)
project(rpmsdk CXX)
set(CMAKE_CXX_STANDARD 17)

# SDK oficial do Discord (vem do .aar por Prefab)
find_package(discord_partner_sdk REQUIRED CONFIG)

add_library(rpmsdk SHARED rpm_sdk.cpp)
target_link_libraries(rpmsdk discord_partner_sdk::discord_partner_sdk log)
