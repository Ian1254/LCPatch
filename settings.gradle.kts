pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven("https://api.xposed.info/")
    }
}

rootProject.name = "LCAutoFont"
include(":app")
include(":virtualapp", ":platform-stubs")
project(":virtualapp").projectDir = file("third_party/virtualapp-upstream/lib")
