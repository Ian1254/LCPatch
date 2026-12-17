#include "../runtime_paths.h"
#include <cassert>
#include <iostream>

int main() {
    const auto original = lcpatch::runtimePaths(nullptr, nullptr);
    const auto empty = lcpatch::runtimePaths("", "");
    assert(original.localize == empty.localize && original.font == empty.font && original.log == empty.log);
    assert(original.localize == "/storage/emulated/0/Android/data/com.ProjectMoon.LimbusCompany/cache/Localize/cn");
    assert(original.font == "/sdcard/Android/data/com.ProjectMoon.LimbusCompany/cache/Localize/cn/ChineseFont.ttf");
    assert(original.log == "/storage/emulated/0/Android/data/com.ProjectMoon.LimbusCompany/cache/lcpatch-native.log");
    const auto container = lcpatch::runtimePaths("/data/user/0/com.lcpatch/files/container-runtime/Localize/cn/", "/data/user/0/com.lcpatch/files/container-runtime/native.log");
    assert(container.font == container.localize + "/ChineseFont.ttf");
    assert(container.log == "/data/user/0/com.lcpatch/files/container-runtime/native.log");
    assert(lcpatch::insideRuntime((container.localize + "/JP_Test.json").c_str(), container.localize));
    assert(lcpatch::insideRuntime(container.localize.c_str(), container.localize));
    assert(!lcpatch::insideRuntime((container.localize + "-other/JP_Test.json").c_str(), container.localize));
    assert(!lcpatch::insideRuntime(nullptr, container.localize));
    assert(lcpatch::runtimePaths(nullptr, "/private/log").font == original.font);
    assert(lcpatch::runtimePaths("/private/runtime", nullptr).log == original.log);
    std::cout << "runtime_paths_test passed\n";
}
