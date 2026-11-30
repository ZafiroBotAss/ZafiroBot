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
        // Termux terminal-emulator / terminal-view se publican solo en JitPack.
        maven { url = uri("https://jitpack.io") }
    }
}

rootProject.name = "GrokBotApp"
include(":app")
