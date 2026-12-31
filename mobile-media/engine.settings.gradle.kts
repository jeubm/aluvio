/*
 * Copyright (C) 2026 ghbarker
 * Originally developed for Nuvio + IPTV
 * https://github.com/homelessbrian/NuvioPlusIPTV
 *
 * SPDX-License-Identifier: GPL-3.0-only
 */
// Full Android builds use the same audited source revision. No moving branches and
// no writes to a developer's supplied checkout. Fetch on a cold cache only.
val pin = "54951ad0aca957299fea1d38f13b76e08097ff60"
val supplied = providers.gradleProperty("nuvioOneDir").orNull
val checkout = supplied?.let { rootDir.resolve(it) }
    ?: gradle.gradleUserHomeDir.resolve("caches/nuvio-media/$pin")
fun git(dir: java.io.File, vararg args: String) {
    providers.exec {
        commandLine(listOf("git", "-C", dir.absolutePath) + args)
    }.result.get().assertNormalExitValue()
}
if (supplied == null && !checkout.resolve("mediaservicecore/LICENSE-MediaServiceCore").isFile) {
    require(!gradle.startParameter.isOffline) {
        "First build requires network access or -PnuvioOneDir=/path/to/Nuvio-One at $pin"
    }
    val parent = checkout.parentFile.apply { mkdirs() }
    val staging = java.nio.file.Files.createTempDirectory(parent.toPath(), "fetch-").toFile()
    try {
        git(staging, "init", "--quiet")
        git(staging, "sparse-checkout", "set", "mediaservicecore")
        git(staging, "remote", "add", "origin", "https://github.com/zoga2o3-ops/Nuvio-One.git")
        git(staging, "fetch", "--depth=1", "--no-tags", "--filter=blob:none", "origin", pin)
        git(staging, "checkout", "--quiet", "--detach", pin)
        require(staging.renameTo(checkout) || checkout.isDirectory) { "Cannot cache Nuvio One dependencies" }
    } finally {
        if (staging.isDirectory) staging.deleteRecursively()
    }
}
val revision = providers.exec {
    commandLine("git", "-C", checkout.absolutePath, "rev-parse", "HEAD")
}.standardOutput.asText.get().trim()
require(revision == pin) {
    "Unsupported Nuvio One revision. See mobile-media/README.md."
}
val pinned = checkout.resolve("mediaservicecore")
require(pinned.resolve("LICENSE-MediaServiceCore").isFile) { "See mobile-media/README.md for the pinned Nuvio One source." }
// Aluvio's engine changes go on a copy, keyed by patch content; the checkout stays untouched.
val patch = rootDir.resolve("mobile-media/motor-youtube.patch")
val patchHash = java.security.MessageDigest.getInstance("SHA-256").digest(patch.readBytes())
    .take(6).joinToString("") { "%02x".format(it) }
val patched = gradle.gradleUserHomeDir.resolve("caches/nuvio-media/$pin-$patchHash")
if (!patched.isDirectory) {
    val changed = providers.exec {
        commandLine("git", "-C", checkout.absolutePath, "status", "--porcelain", "--", "mediaservicecore")
    }.standardOutput.asText.get()
    require(changed.isBlank()) { "The Nuvio One checkout has local changes: they would be built as if they were $pin" }
    val staging = java.nio.file.Files.createTempDirectory(patched.parentFile.apply { mkdirs() }.toPath(), "patch-").toFile()
    try {
        pinned.copyRecursively(staging.resolve("mediaservicecore"))
        // Its own repository, so git apply cannot skip paths because of a parent one.
        git(staging, "init", "--quiet")
        git(staging, "apply", "--whitespace=nowarn", patch.absolutePath)
        require(staging.renameTo(patched) || patched.isDirectory) { "Cannot cache the patched engine" }
    } finally {
        if (staging.isDirectory) staging.deleteRecursively()
    }
}
val source = patched.resolve("mediaservicecore")
include(":mediaservicecore")
project(":mediaservicecore").projectDir = rootDir.resolve("mobile-media/engine")
gradle.extra["mediaCoreSources"] = source
for (component in listOf("mediaserviceinterfaces", "youtubeapi", "sharedutils", "commons-io-2.8.0", "j2v8")) {
    val path = ":mediaservicecore:${component.substringBefore("-2.8.0")}"
    include(path)
    project(path).projectDir = rootDir.resolve("mobile-media/engine/$component")
}
