#pragma once

#include <string>

struct Glory
{
    std::string szHost = SAMP_SERVER_HOST;
    int iPort = SAMP_SERVER_PORT;
};

inline Glory GetGlory()
{
    Glory config;
    return config;
}
