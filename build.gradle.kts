plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
}

subprojects {
    // Lock every resolved configuration so the dependency tree cannot change
    // without a reviewed lockfile update (see docs/BUILDING.md).
    dependencyLocking {
        lockAllConfigurations()
    }

    // `./gradlew resolveAndLockAll --write-locks` refreshes every lockfile.
    tasks.register("resolveAndLockAll") {
        notCompatibleWithConfigurationCache("Resolves configurations at execution time")
        doFirst {
            require(gradle.startParameter.isWriteDependencyLocks) { "Run this task with --write-locks" }
        }
        doLast {
            // Graph resolution is enough to record lock state and avoids
            // artifact-variant selection, which is ambiguous for some AGP test configurations.
            configurations.filter { it.isCanBeResolved }.forEach { it.incoming.resolutionResult.allComponents }
        }
    }

    // Byte-for-byte reproducible archives: no timestamps, stable file order.
    tasks.withType<AbstractArchiveTask>().configureEach {
        isPreserveFileTimestamps = false
        isReproducibleFileOrder = true
    }
}
