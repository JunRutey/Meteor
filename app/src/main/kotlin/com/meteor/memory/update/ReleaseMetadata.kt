package com.meteor.memory.update

import com.meteor.memory.feature.settings.UpdateChannel
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.math.BigInteger
import java.net.URI
import java.net.URISyntaxException

internal data class ReleaseMetadata(
    val version: ReleaseVersion,
    val apkUrl: String,
    /**
     * SHA-256 of the APK exactly as GitHub computed it at upload time (the
     * `digest` asset field, `sha256:` prefix stripped), or null when GitHub
     * has none. This is the checksum every download source is held against —
     * a mirror serves bytes, GitHub vouches for them (ADR-072).
     */
    val sha256: String?,
    val sizeBytes: Long,
    /**
     * Release notes authored in GitHub (the Chinese `docs/releases/<tag>.md`
     * body, or the Chinese template `Prerelease` writes). Shown as plain,
     * scrollable text in the update prompt; the body is external data and is
     * never rendered as HTML.
     */
    val notes: String,
    /**
     * Whether this release came from the prerelease series (ADR-079). Carried so
     * the dialog can warn that installing it replaces the stable build.
     */
    val channel: UpdateChannel = UpdateChannel.STABLE,
)

internal enum class UpdateError {
    NETWORK,
    INVALID_RELEASE,
    NO_APK,
    DOWNLOAD,
    CHECKSUM,
    INSTALL,
}

internal class UpdateException(
    val reason: UpdateError,
    cause: Throwable? = null,
) : Exception(cause)

internal sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState

    /**
     * A newer release exists but the person has not agreed to download it yet
     * (ADR-072).
     *
     * [manual] marks the answer to an explicit 「检查更新」 tap: such a check
     * asks again even for a version this process already prompted about, while
     * the automatic launch check stays quiet after 「稍后再说」.
     */
    data class Available(
        val versionName: String,
        val manual: Boolean = false,
        val notes: String = "",
        /**
         * Which series this release came from (ADR-079): the dialog adds a
         * warning when installing it replaces an existing stable build.
         */
        val channel: UpdateChannel = UpdateChannel.STABLE,
        /**
         * True when this release is **older** than the installed build, i.e. the
         * person is deliberately stepping back to the stable series after
         * running a prerelease (ADR-081).
         *
         * Such a step is offered by the stable channel on purpose: a prerelease
         * is named after the version it will land in (`1.8.2-rc.x`), so it sorts
         * above the current stable `1.8.1` and the stable channel would
         * otherwise answer 「已是最新」 to someone who just switched back and
         * wanted out. The UI says 「退回」 instead of 「更新」, and the install is
         * still a plain overwrite because every build shares one `versionCode`.
         */
        val isRollback: Boolean = false,
        /**
         * True when this release is the **stable shipment of the batch the
         * installed prerelease was testing** (ADR-082). Not a rollback — the
         * version really is newer — but not an ordinary upgrade either: the
         * person is holding a candidate build of this very version, and the
         * dialog should say so instead of announcing a version they already
         * have in spirit.
         */
        val isGraduation: Boolean = false,
    ) : UpdateState

    /**
     * Live download progress. The foreground dialog and the notification read
     * the same numbers; [totalBytes] is 0 while the size is still unknown.
     */
    data class Downloading(
        val versionName: String,
        val downloadedBytes: Long = 0,
        val totalBytes: Long = 0,
    ) : UpdateState
    data class ReadyToInstall(val versionName: String) : UpdateState
    data class InstallPermissionRequired(val versionName: String) : UpdateState
    data class Failed(val reason: UpdateError) : UpdateState
}

internal fun parseReleaseMetadata(
    json: String,
    channel: UpdateChannel = UpdateChannel.STABLE,
): ReleaseMetadata {
    try {
        val release = JSONObject(json)
        // A draft is never downloadable, on any channel: the API does not hand
        // drafts to unauthenticated callers, and this keeps that assumption
        // explicit rather than implicit.
        if (release.getBoolean("draft")) {
            throw UpdateException(UpdateError.INVALID_RELEASE)
        }
        // Prerelease *releases* are only acceptable on the prerelease channel;
        // a `-rc.` version string is handled by the version check below.
        if (release.getBoolean("prerelease") && channel == UpdateChannel.STABLE) {
            throw UpdateException(UpdateError.INVALID_RELEASE)
        }

        val version = ReleaseVersion.parse(release.getString("tag_name"))
            ?: throw UpdateException(UpdateError.INVALID_RELEASE)
        // The tag shape decides whether this build may be installed on the
        // current channel, and it is independent of the GitHub `prerelease`
        // flag: a stable release carrying a prerelease tag would sort below its
        // own base version and could never be offered to a stable install.
        if (version.isPrerelease && channel == UpdateChannel.STABLE) {
            throw UpdateException(UpdateError.INVALID_RELEASE)
        }

        val assets = release.getJSONArray("assets")
        val apkAssets = (0 until assets.length())
            .map { assets.getJSONObject(it) }
            .filter { it.getString("name").endsWith(".apk", ignoreCase = true) }
        if (apkAssets.size != 1) throw UpdateException(UpdateError.NO_APK)

        val apkAsset = apkAssets.single()
        val apkUrl = apkAsset.getString("browser_download_url")
        val uri = try {
            URI(apkUrl)
        } catch (failure: URISyntaxException) {
            throw UpdateException(UpdateError.INVALID_RELEASE, failure)
        }
        if (
            uri.scheme != "https" ||
            uri.host != RELEASE_HOST ||
            uri.userInfo != null ||
            uri.port != -1 ||
            uri.query != null ||
            uri.fragment != null ||
            uri.path?.startsWith(RELEASE_ASSET_PATH) != true
        ) {
            throw UpdateException(UpdateError.INVALID_RELEASE)
        }
        return ReleaseMetadata(
            version = version,
            apkUrl = apkUrl,
            sha256 = parseSha256Digest(apkAsset.optString("digest")),
            sizeBytes = apkAsset.optLong("size"),
            notes = parseReleaseNotes(release.optString("body")),
            channel = if (version.isPrerelease || release.getBoolean("prerelease")) {
                UpdateChannel.PRERELEASE
            } else {
                UpdateChannel.STABLE
            },
        )
    } catch (failure: JSONException) {
        throw UpdateException(UpdateError.INVALID_RELEASE, failure)
    }
}

/**
 * True when a version name carries a semver prerelease segment, i.e. it is a
 * prerelease build (`1.8.1-rc.82.ec8c49e`). Used by the UI to label a version
 * whose [UpdateState] no longer carries the channel — a download in progress or
 * a package already on disk.
 */
internal fun isPrereleaseVersionName(versionName: String): Boolean =
    ReleaseVersion.parse(versionName)?.isPrerelease == true

/**
 * Whether the updater should offer [candidate] to an install running
 * [current] while following [channel] (ADR-081).
 *
 * The two channels answer a subtly different question, and conflating them is
 * what made the stable channel refuse to let a prerelease user leave:
 *
 * - **Prerelease channel — "is there something newer?"** The candidate must
 *   outrank the installed build. This is what keeps a person on `1.8.2-rc.88`
 *   from being re-prompted about that very build, and from being walked
 *   backwards through the series.
 * - **Stable channel — "what is the newest stable, if I am not on it?"** An
 *   ordinary ordering test is wrong here. A prerelease is named after the
 *   version it will land in (`1.8.2-rc.x` above stable `1.8.1`), so someone on a
 *   prerelease would be told 「已是最新」 forever and could never step back.
 *   Switching to the stable channel *is* the request to be on the stable
 *   release, so any stable build other than the running one is offered — and
 *   going backwards is labelled a rollback by the caller.
 */
internal fun offers(candidate: ReleaseMetadata, current: ReleaseVersion, channel: UpdateChannel): Boolean =
    when (channel) {
        UpdateChannel.PRERELEASE -> candidate.version > current
        UpdateChannel.STABLE -> candidate.version != current
    }

/**
 * Picks the release a [channel] install may move to from GitHub's `/releases`
 * list (ADR-079), or null when the list offers nothing newer-looking.
 *
 * The endpoint returns newest-*published* first, which is not the same as
 * newest by version, so the list is ranked by [ReleaseVersion] instead. On the
 * stable channel only releases with a stable tag compete, which reproduces what
 * `/releases/latest` would have returned. On the prerelease channel both series
 * compete and semantic version precedence decides: `1.8.1-rc.82.x` sorts below
 * `1.8.1`, so opting into prereleases never downgrades an install that already
 * has the stable build of the same base version, and rolling back to stable is
 * always one channel switch away.
 *
 * **The one exception is a graduation** (ADR-082). When the installed build is
 * a prerelease and a stable release now outranks it, that stable is the
 * *shipment* of the batch [current] was testing: the person is holding a dead
 * candidate and should be moved onto the released line, even though some other
 * pull request has published a newer prerelease in the meantime. Ranking alone
 * would never surface it — a newer `1.8.3-rc.x` always outranks `1.8.2` — so the
 * graduation candidate wins over the highest-ranked release here rather than in
 * the caller.
 *
 * [skipVersion] is the version the person pressed 「忽略此版本」 on. It only
 * suppresses the *graduation* preference: falling back to the newest release
 * keeps a skipped stable from silencing the whole prerelease channel forever,
 * while leaving the ordinary ranking (and the settings row) untouched.
 *
 * A draft is skipped. A malformed entry is skipped rather than failing the whole
 * check: the list routinely contains releases for builds this version of the app
 * does not understand, and one bad entry must not hide a good one.
 */
internal fun selectBestRelease(
    json: String,
    channel: UpdateChannel,
    current: ReleaseVersion,
    skipVersion: String? = null,
): ReleaseMetadata? {
    val releases = try {
        JSONArray(json)
    } catch (failure: JSONException) {
        throw UpdateException(UpdateError.INVALID_RELEASE, failure)
    }

    var best: ReleaseMetadata? = null
    var graduation: ReleaseMetadata? = null
    for (index in 0 until releases.length()) {
        val entry = releases.optJSONObject(index) ?: continue
        if (entry.optBoolean("draft")) continue
        val candidate = runCatching { parseReleaseMetadata(entry.toString(), channel) }
            .getOrNull() ?: continue
        val ranked = best
        if (ranked == null || candidate.version > ranked.version) best = candidate
        if (isStableGraduation(candidate, current)) {
            val alreadyFound = graduation
            if (alreadyFound == null || candidate.version > alreadyFound.version) {
                graduation = candidate
            }
        }
    }
    val graduating = graduation?.takeIf { it.version.toString() != skipVersion }
    return graduating ?: best
}

/**
 * True when [candidate] is the stable release that supersedes the installed
 * prerelease [current] (ADR-082).
 *
 * A prerelease is named after the version it will land in, so its base version
 * shipping as a stable is the moment the build stops being a candidate and
 * becomes something to move off. Both checks matter: the candidate has to be
 * *stable* (another rc is not a shipment) and it has to outrank the install
 * (a stable below it means the base has not shipped yet, which is the rollback
 * case ADR-081 covers, not this one).
 */
internal fun isStableGraduation(candidate: ReleaseMetadata, current: ReleaseVersion): Boolean =
    current.isPrerelease &&
        candidate.channel == UpdateChannel.STABLE &&
        candidate.version > current

/**
 * Normalises the GitHub release body for the update dialog.
 *
 * The body is our own Chinese release note, but it is still external text: it
 * is capped, the footer badge line is dropped, and the UI renders it as plain
 * text. Null/blank bodies become an empty string so the dialog can fall back
 * to its 「暂无更新说明」 copy.
 */
internal fun parseReleaseNotes(raw: String?): String =
    raw.orEmpty()
        .lineSequence()
        .filterNot { it.trimStart().startsWith("[![](") }
        .joinToString("\n")
        .trim()
        .take(MAX_RELEASE_NOTES_CHARS)

private const val MAX_RELEASE_NOTES_CHARS = 12_000

/**
 * GitHub stores release-asset digests as `sha256:<hex>`; uploads older than the
 * 2025 immutable-releases rollout carry no digest at all (JSON null). Anything
 * not matching that shape is treated as "no checksum" — the download falls back
 * to size validation instead of comparing against a poisoned value.
 */
internal fun parseSha256Digest(raw: String?): String? {
    val value = raw?.trim().orEmpty()
    if (!value.startsWith(DIGEST_PREFIX)) return null
    val hex = value.removePrefix(DIGEST_PREFIX)
    if (hex.length != SHA256_HEX_LENGTH) return null
    if (hex.any { char -> char.lowercaseChar() !in '0'..'9' && char.lowercaseChar() !in 'a'..'f' }) {
        return null
    }
    return hex.lowercase()
}

internal data class ReleaseVersion private constructor(
    private val major: BigInteger,
    private val minor: BigInteger,
    private val patch: BigInteger,
    private val prerelease: List<String>?,
    private val buildMetadata: String?,
) : Comparable<ReleaseVersion> {

    val isPrerelease: Boolean get() = prerelease != null

    override fun compareTo(other: ReleaseVersion): Int {
        compareValues(major, other.major).takeIf { it != 0 }?.let { return it }
        compareValues(minor, other.minor).takeIf { it != 0 }?.let { return it }
        compareValues(patch, other.patch).takeIf { it != 0 }?.let { return it }

        val left = prerelease
        val right = other.prerelease
        if (left == null && right == null) return 0
        if (left == null) return 1
        if (right == null) return -1

        for (index in 0 until minOf(left.size, right.size)) {
            val comparison = compareIdentifier(left[index], right[index])
            if (comparison != 0) return comparison
        }
        return left.size.compareTo(right.size)
    }

    override fun toString(): String = buildString {
        append("$major.$minor.$patch")
        prerelease?.let { append("-${it.joinToString(".")}") }
        buildMetadata?.let { append("+$it") }
    }

    private fun compareIdentifier(left: String, right: String): Int {
        val leftNumeric = left.all(Char::isDigit)
        val rightNumeric = right.all(Char::isDigit)
        return when {
            leftNumeric && rightNumeric -> BigInteger(left).compareTo(BigInteger(right))
            leftNumeric -> -1
            rightNumeric -> 1
            else -> left.compareTo(right)
        }
    }

    companion object {
        private val VERSION_PATTERN = Regex(
            "^v?(0|[1-9]\\d*)\\.(0|[1-9]\\d*)\\.(0|[1-9]\\d*)" +
                "(?:-([0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*))?" +
                "(?:\\+([0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*))?$",
        )

        fun parse(value: String): ReleaseVersion? {
            val match = VERSION_PATTERN.matchEntire(value) ?: return null
            return ReleaseVersion(
                major = match.groupValues[1].toBigIntegerOrNull() ?: return null,
                minor = match.groupValues[2].toBigIntegerOrNull() ?: return null,
                patch = match.groupValues[3].toBigIntegerOrNull() ?: return null,
                prerelease = match.groupValues[4].takeIf(String::isNotEmpty)?.split('.'),
                buildMetadata = match.groupValues[5].takeIf(String::isNotEmpty),
            )
        }
    }
}

private const val RELEASE_HOST = "github.com"
private const val RELEASE_ASSET_PATH = "/JunRutey/Meteor/releases/download/"
private const val DIGEST_PREFIX = "sha256:"
private const val SHA256_HEX_LENGTH = 64
