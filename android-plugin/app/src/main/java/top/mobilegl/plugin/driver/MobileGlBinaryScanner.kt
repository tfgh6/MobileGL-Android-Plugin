// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.driver

import java.io.File
import java.io.InputStream

private const val SCAN_CHUNK_BYTES = 256 * 1024
private const val SCAN_OVERLAP_BYTES = 1024
private const val MAX_BUILD_METADATA_MATCHES = 256
private const val MAX_BUILD_METADATA_DISTANCE = 1024L

private val VERSION_REGEX =
    Regex("MobileGL\\s+v?([0-9][0-9A-Za-z._+\\-]{0,40})")
private val COMMIT_REGEX = Regex("GIT@([0-9a-fA-F]{6,40})")

internal data class BinaryInspection(
    val version: String?,
    val commit: String?,
    val hasMobileGlMarker: Boolean,
    val hasDriverPostEntryPoint: Boolean,
    val hasEglEntryPoints: Boolean,
    val hasSfpewMarker: Boolean,
)

/**
 * Inspects a native library in bounded streaming windows.
 *
 * The import path uses this single pass for signatures and build metadata so a large .so is
 * never loaded into one String/ByteArray. The overlap keeps tokens intact across chunk edges.
 */
internal fun inspectBinary(file: File): BinaryInspection =
    file.inputStream().use(::inspectBinary)

internal fun inspectBinary(input: InputStream): BinaryInspection {
    val versions = linkedMapOf<Long, String>()
    val commits = linkedMapOf<Long, String>()
    var hasMobileGlMarker = false
    var hasDriverPostEntryPoint = false
    var hasEglGetDisplay = false
    var hasGlGetString = false
    var hasSfpewMarker = false

    forEachTextWindow(input) { text, offset ->
        if (text.contains("MobileGL")) hasMobileGlMarker = true
        if (text.contains("nativeRunDriverPost") || text.contains("MobileGL Driver POST")) {
            hasDriverPostEntryPoint = true
        }
        if (text.contains("eglGetDisplay")) hasEglGetDisplay = true
        if (text.contains("glGetString")) hasGlGetString = true
        if (text.contains("SimpleFPE") || text.contains("SFPEW")) hasSfpewMarker = true

        VERSION_REGEX.findAll(text).forEach { match ->
            match.groups[1]?.value?.let {
                recordBoundedMatch(versions, offset + match.range.first, it)
            }
        }
        COMMIT_REGEX.findAll(text).forEach { match ->
            match.groups[1]?.value?.let {
                recordBoundedMatch(commits, offset + match.range.first, it)
            }
        }
    }

    val (version, commit) = nearestBuildMetadata(versions, commits)
    return BinaryInspection(
        version = version,
        commit = commit,
        hasMobileGlMarker = hasMobileGlMarker,
        hasDriverPostEntryPoint = hasDriverPostEntryPoint,
        hasEglEntryPoints = hasEglGetDisplay && hasGlGetString,
        hasSfpewMarker = hasSfpewMarker,
    )
}

internal fun scanMobileGlVersion(file: File): Pair<String?, String?> {
    val inspection = inspectBinary(file)
    return inspection.version to inspection.commit
}

internal fun scanMobileGlVersion(input: InputStream): Pair<String?, String?> {
    val inspection = inspectBinary(input)
    return inspection.version to inspection.commit
}

/** Kept as a focused helper for JVM tests and legacy callers. */
internal fun isMobileGlLibrary(file: File): Boolean {
    val inspection = inspectBinary(file)
    return inspection.hasMobileGlMarker &&
        (inspection.hasDriverPostEntryPoint || inspection.hasEglEntryPoints)
}

private fun nearestBuildMetadata(
    versions: Map<Long, String>,
    commits: Map<Long, String>,
): Pair<String?, String?> {
    if (versions.isEmpty()) return null to commits.entries.firstOrNull()?.value

    val bestVersion = versions.entries.last()
    val followingCommit = commits.entries
        .asSequence()
        .filter { commit ->
            commit.key >= bestVersion.key &&
                commit.key - bestVersion.key <= MAX_BUILD_METADATA_DISTANCE
        }
        .minByOrNull { it.key }
    if (followingCommit != null) return bestVersion.value to followingCommit.value

    var bestCommit = commits.entries.firstOrNull()
    var bestDistance = Long.MAX_VALUE
    for (commit in commits) {
        val distance = kotlin.math.abs(bestVersion.key - commit.key)
        if (distance < bestDistance) {
            bestDistance = distance
            bestCommit = commit
        }
    }
    return bestVersion.value to bestCommit?.value
}

/**
 * Keeps only the most recent candidates. Normal binaries contain a handful of build
 * markers; the cap prevents a crafted file from turning the nearest-pair search into an
 * unbounded memory/time sink.
 */
private fun recordBoundedMatch(
    matches: LinkedHashMap<Long, String>,
    offset: Long,
    value: String,
) {
    matches[offset] = value
    while (matches.size > MAX_BUILD_METADATA_MATCHES) {
        matches.remove(matches.keys.first())
    }
}

private inline fun forEachTextWindow(
    input: InputStream,
    visit: (text: String, absoluteOffset: Long) -> Unit,
) {
    val buffer = ByteArray(SCAN_CHUNK_BYTES)
    var carry = ByteArray(0)
    var totalRead = 0L
    while (true) {
        val read = input.read(buffer)
        if (read < 0) break
        if (read == 0) continue

        val window = ByteArray(carry.size + read)
        System.arraycopy(carry, 0, window, 0, carry.size)
        System.arraycopy(buffer, 0, window, carry.size, read)
        val absoluteOffset = totalRead - carry.size
        visit(String(window, Charsets.ISO_8859_1), absoluteOffset)

        val carrySize = minOf(SCAN_OVERLAP_BYTES, window.size)
        carry = window.copyOfRange(window.size - carrySize, window.size)
        totalRead += read
    }
}
