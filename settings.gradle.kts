pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google(); mavenCentral()
        // Termux's terminal emulator and terminal view libraries are published through JitPack.
        maven {
            url = uri("https://jitpack.io")
            content { includeGroup("com.github.termux.termux-app") }
        }
    }
}
rootProject.name = "AppBuilder"
include(":app")
