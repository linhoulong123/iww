pluginManagement {
    repositories {
        maven { url=uri("https://maven.aliyun.com/repository/google") }

        maven { url=uri("https://maven.aliyun.com/repository/releases") }

        maven { url=uri("https://maven.aliyun.com/repository/central") }

        maven { url=uri("https://maven.aliyun.com/repository/public") }

        maven { url=uri("https://maven.aliyun.com/repository/gradle-plugin") }

        maven { url=uri("https://maven.aliyun.com/repository/apache-snapshots") }

        maven { url=uri("https://maven.aliyun.com/nexus/content/groups/public/")}

        maven { url = uri("https://maven.aliyun.com/repository/central") }

        maven { url = uri("https://maven.aliyun.com/repository/public") }

        maven { url=uri( "https://api.xposed.info/")}

//maven { url=uri("https://mvnrepository.com") }

        maven { url=uri("https://jitpack.io") }

        maven { url = uri("https://repo1.maven.org/maven2") }

        maven { url = uri("https://repo2.maven.org/maven2") }

        google()

        mavenCentral()

        gradlePluginPortal()

        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }


    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Iww"
include(":app")
