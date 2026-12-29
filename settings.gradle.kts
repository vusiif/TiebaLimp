pluginManagement {
    val useAliyunMirrors = providers.gradleProperty("useAliyunMirrors")
        .map { it.equals("true", ignoreCase = true) }
        .getOrElse(false)
    repositories {
        gradlePluginPortal()
        google()
        mavenCentral()
        if (useAliyunMirrors) {
            maven("https://maven.aliyun.com/repository/central")
            maven("https://maven.aliyun.com/repository/google")
            maven("https://maven.aliyun.com/repository/gradle-plugin")
            maven("https://maven.aliyun.com/repository/public")
        }
    }
}

val useAliyunMirrors = providers.gradleProperty("useAliyunMirrors")
    .map { it.equals("true", ignoreCase = true) }
    .getOrElse(false)

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        if (useAliyunMirrors) {
            maven("https://maven.aliyun.com/repository/google")
            maven("https://maven.aliyun.com/repository/central")
            maven("https://maven.aliyun.com/repository/public")
        }
        maven("https://jitpack.io") {
            content {
                includeGroup("com.github.gzu-liyujiang")
                includeGroup("com.github.getActivity")
                includeGroup("com.github.yalantis")
            }
        }
    }
}

rootProject.name = "TiebaLimp"
include(":app")
include(":core:common")
include(":core:proto")
include(":core:network")
include(":core:database")
