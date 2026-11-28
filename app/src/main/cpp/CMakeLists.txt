cmake_minimum_required(VERSION 3.22.1)
project("voiceengine")

find_package(oboe REQUIRED CONFIG)

add_library(voiceengine SHARED native-lib.cpp)

target_link_libraries(
    voiceengine
    oboe::oboe
    log
)
