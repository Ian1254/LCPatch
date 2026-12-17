#pragma once
#include <cstdlib>
#include <string>

namespace lcpatch {
struct RuntimePaths {
    std::string localize;
    std::string font;
    std::string log;
};

inline RuntimePaths runtimePaths(const char* directory, const char* log) {
    const bool overridden = directory && *directory;
    std::string localize = overridden ? directory :
        "/storage/emulated/0/Android/data/com.ProjectMoon.LimbusCompany/cache/Localize/cn";
    // Normalize trailing separators for both concatenation and recursion checks.
    while (localize.size() > 1 && localize.back() == '/') localize.pop_back();
    return {localize, overridden ? localize + (localize == "/" ? "" : "/") + "ChineseFont.ttf" :
        "/sdcard/Android/data/com.ProjectMoon.LimbusCompany/cache/Localize/cn/ChineseFont.ttf",
        log && *log ? log :
        "/storage/emulated/0/Android/data/com.ProjectMoon.LimbusCompany/cache/lcpatch-native.log"};
}

inline bool insideRuntime(const char* path, const std::string& directory) {
    if (!path) return false;
    const std::string value(path);
    return value == directory || (value.compare(0, directory.size(), directory) == 0 &&
        (directory == "/" || (value.size() > directory.size() && value[directory.size()] == '/')));
}
}
