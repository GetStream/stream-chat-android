pluginManagement {
	repositories {
		mavenLocal()
		// fetch plugins from google maven (https://maven.google.com)
		google {
			content {
				includeGroupByRegex("androidx\\..*")
				includeGroupByRegex("com\\.android(\\..*|)")
				includeGroupByRegex("com\\.google\\.android\\..*")
				includeGroupByRegex("com\\.google\\.firebase(\\..*|)")
				includeGroupByRegex("com\\.google\\.gms(\\..*|)")
				includeGroupByRegex("com\\.google\\.mlkit")
				includeGroupByRegex("com\\.google\\.oboe")
				includeGroupByRegex("com\\.google\\.prefab")
				includeGroupByRegex("com\\.google\\.testing\\.platform")
			}
			mavenContent {
				releasesOnly()
			}
		}

		// fetch plugins from gradle plugin portal (https://plugins.gradle.org)
		gradlePluginPortal()

		// Fallback for the rest of the dependencies
		mavenCentral()

		maven("https://stream-io-repo.com") {
			content {
				// Subgroups too: a convention plugin's marker uses the plugin id as its group.
				includeGroupAndSubgroups("io.getstream")
			}
		}
	}
	resolutionStrategy {
		eachPlugin {
			when(requested.id.id) {
				"shot" -> { useModule("com.karumi:shot:${requested.version}") }
			}
		}
	}
}

plugins {
	id("com.gradle.enterprise") version "3.7"
}
include (
        ":stream-chat-android-ai-a2ui",
        ":stream-chat-android-ai-compose",
        ":stream-chat-android-ai-compose-sample",
        ":stream-chat-android-ai-ondevice",
        ":stream-chat-android-ai-openui",
        ":stream-chat-android-ui-common",
		":stream-chat-android-ui-components",
		":stream-chat-android-ui-components-sample",
		":stream-chat-android-ui-guides",
		":stream-chat-android-client",
		":stream-chat-android-client-test",
		":stream-chat-android-core",
		":stream-chat-android-e2e-test",
		":stream-chat-android-test",
		":stream-chat-android-docs",
		":stream-chat-android-previewdata",
		":stream-chat-android-compose",
		":stream-chat-android-compose-sample",
		":stream-chat-android-markdown-transformer",
		":stream-chat-android-ui-uitests",
		":stream-chat-android-benchmark",
		":metrics:stream-chat-android-metrics",
)

dependencyResolutionManagement {
	repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
	repositories {
		// fetch plugins from google maven (https://maven.google.com)
		google() {
			content {
				includeGroupByRegex("androidx\\..*")
				includeGroupByRegex("com\\.android(\\..*|)")
				includeGroupByRegex("com\\.google\\.android\\..*")
				includeGroupByRegex("com\\.google\\.firebase(\\..*|)")
				includeGroupByRegex("com\\.google\\.gms(\\..*|)")
				includeGroupByRegex("com\\.google\\.mlkit")
				includeGroupByRegex("com\\.google\\.oboe")
				includeGroupByRegex("com\\.google\\.prefab")
				includeGroupByRegex("com\\.google\\.testing\\.platform")
			}
			mavenContent {
				releasesOnly()
			}
		}

		maven(url = "https://developer.huawei.com/repo/") {
			content {
				includeGroup("com.huawei.agconnect")
				includeGroup("com.huawei.android.hms")
				includeGroup("com.huawei.hms")
				includeGroup("com.huawei.hmf")
			}
		}

		// Fallback for the rest of the dependencies
		mavenCentral()

		maven("https://stream-io-repo.com") {
			content {
				includeGroup("io.getstream")
			}
		}
	}
}

gradleEnterprise {
	buildScan {
		termsOfServiceUrl = "https://gradle.com/terms-of-service"
		termsOfServiceAgree = "yes"
	}
}
