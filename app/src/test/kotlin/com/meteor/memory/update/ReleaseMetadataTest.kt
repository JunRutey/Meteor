package com.meteor.memory.update

import com.meteor.memory.feature.settings.UpdateChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseMetadataTest {

    @Test
    fun `version comparison handles numeric segments and prereleases`() {
        val current = requireNotNull(ReleaseVersion.parse("0.8.9"))
        val nextMinor = requireNotNull(ReleaseVersion.parse("v0.9.0"))

        assertTrue(nextMinor > current)
        assertTrue(
            requireNotNull(ReleaseVersion.parse("1.0.0")) >
                requireNotNull(ReleaseVersion.parse("0.99.99")),
        )
        assertTrue(
            requireNotNull(ReleaseVersion.parse("1.0.0")) >
                requireNotNull(ReleaseVersion.parse("1.0.0-rc.2")),
        )
        assertTrue(
            requireNotNull(ReleaseVersion.parse("1.0.0-rc.10")) >
                requireNotNull(ReleaseVersion.parse("1.0.0-rc.2")),
        )
        assertEquals(0, requireNotNull(ReleaseVersion.parse("v1.2.3")).compareTo(
            requireNotNull(ReleaseVersion.parse("1.2.3")),
        ))
    }

    @Test
    fun `release parser accepts the single GitHub APK asset`() {
        val release = parseReleaseMetadata(releaseJson())

        assertEquals("0.9.0", release.version.toString())
        assertEquals(
            "https://github.com/JunRutey/Meteor/releases/download/v0.9.0/app-release.apk",
            release.apkUrl,
        )
        // Releases uploaded before GitHub started computing digests carry none;
        // the parser must tolerate that instead of inventing a checksum.
        assertEquals(null, release.sha256)
        assertEquals(0L, release.sizeBytes)
        assertEquals("## 新增\n\n- 更新弹窗显示更新日志", release.notes)
    }

    @Test
    fun `release notes drop the badge footer and cap oversized bodies`() {
        assertEquals("## 新增\n\n- 一条说明", parseReleaseNotes(
            "## 新增\n\n- 一条说明\n\n[![](https://example.com/badge.svg)](https://example.com)\n",
        ))
        assertEquals("", parseReleaseNotes(null))
        assertEquals("", parseReleaseNotes("   \n"))
        assertTrue(parseReleaseNotes("x".repeat(20_000)).length <= 12_000)
    }

    @Test
    fun `release parser carries the official digest and size`() {
        val digest = "15fd4a442499e42fbdb55ecbb9d514b488115cf60567ca1a8394be602e2773c4"
        val release = parseReleaseMetadata(releaseJson(digest = "sha256:$digest", size = 6_073_579L))

        assertEquals(digest, release.sha256)
        assertEquals(6_073_579L, release.sizeBytes)
    }

    @Test
    fun `digest parser ignores values that are not a sha256 hex digest`() {
        val digest = "15fd4a442499e42fbdb55ecbb9d514b488115cf60567ca1a8394be602e2773c4"

        assertEquals(digest, parseSha256Digest("sha256:$digest"))
        assertEquals(digest, parseSha256Digest("sha256:${digest.uppercase()}"))
        assertEquals(null, parseSha256Digest(null))
        assertEquals(null, parseSha256Digest(""))
        assertEquals(null, parseSha256Digest("md5:$digest"))
        assertEquals(null, parseSha256Digest("sha256:not-hex"))
        assertEquals(null, parseSha256Digest("sha256:abcd"))
    }

    @Test
    fun `release parser rejects non-GitHub APK URLs`() {
        val error = assertThrows(UpdateException::class.java) {
            parseReleaseMetadata(
                releaseJson("https://example.com/app.apk"),
            )
        }

        assertEquals(UpdateError.INVALID_RELEASE, error.reason)
    }

    @Test
    fun `release parser rejects prereleases`() {
        val error = assertThrows(UpdateException::class.java) {
            parseReleaseMetadata(releaseJson(prerelease = true))
        }

        assertEquals(UpdateError.INVALID_RELEASE, error.reason)
    }

    @Test
    fun `the prerelease channel accepts a prerelease the stable channel rejects`() {
        val release = parseReleaseMetadata(
            releaseJson(prerelease = true, tag = "v1.8.1-rc.82.ec8c49e"),
            UpdateChannel.PRERELEASE,
        )

        assertEquals("1.8.1-rc.82.ec8c49e", release.version.toString())
        assertEquals(UpdateChannel.PRERELEASE, release.channel)
    }

    @Test
    fun `a prerelease tag is refused on the stable channel even without the flag`() {
        // The GitHub flag and the tag shape are independent inputs; either one
        // naming a prerelease must keep it off the stable channel.
        val error = assertThrows(UpdateException::class.java) {
            parseReleaseMetadata(releaseJson(tag = "v1.8.1-rc.82.ec8c49e"))
        }

        assertEquals(UpdateError.INVALID_RELEASE, error.reason)
    }

    @Test
    fun `a stable release is offered on both channels`() {
        val stable = parseReleaseMetadata(releaseJson(tag = "v1.8.1"), UpdateChannel.PRERELEASE)

        assertEquals("1.8.1", stable.version.toString())
        assertEquals(UpdateChannel.STABLE, stable.channel)
    }

    @Test
    fun `the version list picks the highest stable release on the stable channel`() {
        val best = bestRelease(
            releaseListJson(
                // Newest *published* first, which is deliberately not the
                // newest by version: 1.7.0 was re-published after 1.8.0.
                releaseListEntry("v1.8.1-rc.82.ec8c49e", prerelease = true),
                releaseListEntry("v1.7.0"),
                releaseListEntry("v1.8.0"),
            ),
            UpdateChannel.STABLE,
        )

        assertEquals("1.8.0", best?.version.toString())
        assertEquals(UpdateChannel.STABLE, best?.channel)
    }

    @Test
    fun `the version list picks the highest prerelease on the prerelease channel`() {
        val best = bestRelease(
            releaseListJson(
                releaseListEntry("v1.8.1-rc.9.aaaaaaaa", prerelease = true),
                releaseListEntry("v1.8.1-rc.82.ec8c49e", prerelease = true),
                releaseListEntry("v1.8.0"),
            ),
            UpdateChannel.PRERELEASE,
        )

        // Same base version, so the PR number decides: 82 > 9.
        assertEquals("1.8.1-rc.82.ec8c49e", best?.version.toString())
        assertEquals(UpdateChannel.PRERELEASE, best?.channel)
    }

    @Test
    fun `a stable release outranks its own prerelease`() {
        // Rolling back is safe: an install on 1.8.2-rc.82 is offered 1.8.2.
        // The converse does NOT hold and must not be assumed — see the test
        // below, which is the bug ADR-080 fixed.
        val best = bestRelease(
            releaseListJson(
                releaseListEntry("v1.8.2-rc.82.ec8c49e", prerelease = true),
                releaseListEntry("v1.8.2"),
            ),
            UpdateChannel.PRERELEASE,
        )

        assertEquals("1.8.2", best?.version.toString())
        assertEquals(UpdateChannel.STABLE, best?.channel)
    }

    @Test
    fun `a prerelease built on the next version outranks the current stable`() {
        // ADR-080. Prereleases are named after the version they will land in
        // (1.8.2-rc.x while 1.8.1 is the published stable), which is what lets
        // an install on 1.8.1 actually receive them. Naming them 1.8.1-rc.x
        // instead sorted below 1.8.1 and made the prerelease channel dead.
        val best = bestRelease(
            releaseListJson(
                releaseListEntry("v1.8.1-rc.87.c3de359", prerelease = true),
                releaseListEntry("v1.8.2-rc.88.da3da8e", prerelease = true),
                releaseListEntry("v1.8.1"),
            ),
            UpdateChannel.PRERELEASE,
        )

        assertEquals("1.8.2-rc.88.da3da8e", best?.version.toString())
        assertEquals(UpdateChannel.PRERELEASE, best?.channel)
    }

    @Test
    fun `an install on the published stable still sees the stable channel as up to date`() {
        // The other half of the fix: raising the prerelease above the stable
        // must not leak it into the stable channel.
        val stable = bestRelease(
            releaseListJson(
                releaseListEntry("v1.8.2-rc.88.da3da8e", prerelease = true),
                releaseListEntry("v1.8.1"),
            ),
            UpdateChannel.STABLE,
        )

        assertEquals("1.8.1", stable?.version.toString())
        assertEquals(UpdateChannel.STABLE, stable?.channel)
    }

    // --- ADR-081: the stable channel offers a way back ----------------------

    private val rc88 = requireNotNull(ReleaseVersion.parse("1.8.2-rc.88.da3da8e"))
    private val stable181 = requireNotNull(ReleaseVersion.parse("1.8.1"))

    private fun metadata(version: String) = parseReleaseMetadata(
        releaseJson(tag = "v$version"),
        UpdateChannel.PRERELEASE,
    )

    @Test
    fun `the stable channel offers an older stable to an install on a prerelease`() {
        // Someone running 1.8.2-rc.88 switches the channel back to stable. The
        // newest stable is 1.8.1 — older, but that is exactly the request. A
        // plain `candidate > current` test answered 「已是最新」 and trapped them
        // on the prerelease forever.
        assertTrue(offers(metadata("1.8.1"), rc88, UpdateChannel.STABLE))
    }

    @Test
    fun `the stable channel stays quiet when the install already is that stable`() {
        assertFalse(offers(metadata("1.8.1"), stable181, UpdateChannel.STABLE))
    }

    @Test
    fun `the prerelease channel never offers the same prerelease twice`() {
        // On the prerelease channel the ordinary ordering rule still applies,
        // so a person on 1.8.2-rc.88 is not re-prompted about 1.8.2-rc.88 and
        // is not walked backwards through the series.
        assertFalse(offers(metadata("1.8.2-rc.88.da3da8e"), rc88, UpdateChannel.PRERELEASE))
        assertFalse(offers(metadata("1.8.1"), rc88, UpdateChannel.PRERELEASE))
        assertTrue(offers(metadata("1.8.2-rc.89.eeeeeee"), rc88, UpdateChannel.PRERELEASE))
    }

    @Test
    fun `drafts and unusable entries are skipped instead of failing the check`() {
        val best = bestRelease(
            releaseListJson(
                releaseListEntry("v2.0.0", draft = true),
                // No APK asset: unusable, must not hide the good release below.
                releaseListEntry("v1.9.0", apk = false),
                releaseListEntry("not-a-version"),
                releaseListEntry("v1.8.0"),
            ),
            UpdateChannel.PRERELEASE,
        )

        assertEquals("1.8.0", best?.version.toString())
    }

    @Test
    fun `an empty list means nothing to offer`() {
        assertNull(bestRelease("[]", UpdateChannel.PRERELEASE))
        assertNull(
            bestRelease(releaseListJson(releaseListEntry("v9.0.0", draft = true)), UpdateChannel.STABLE),
        )
    }

    // --- ADR-082: a shipped stable outranks a newer prerelease --------------

    private val rc89 = "1.8.2-rc.89.1a3c681"

    @Test
    fun `the stable shipment wins over a newer prerelease for an install on an rc`() {
        // This is the reported bug. Running 1.8.2-rc.89, with 1.8.2 shipped and
        // 1.8.3-rc.91 published by another pull request, pure ranking picks
        // 1.8.3-rc.91 and the person never hears that their own batch shipped.
        val best = selectBestRelease(
            releaseListJson(
                releaseListEntry("v1.8.3-rc.91.684602f", prerelease = true),
                releaseListEntry("v1.8.2"),
                releaseListEntry("v1.8.1"),
            ),
            UpdateChannel.PRERELEASE,
            requireNotNull(ReleaseVersion.parse(rc89)),
        )

        assertEquals("1.8.2", best?.version.toString())
        assertEquals(UpdateChannel.STABLE, best?.channel)
    }

    @Test
    fun `a stable that has not shipped yet is not a graduation`() {
        // 1.8.1 is stable but older than the rc, so the batch has not shipped:
        // ordinary ranking applies and the newer rc is offered as before.
        val best = selectBestRelease(
            releaseListJson(
                releaseListEntry("v1.8.3-rc.91.684602f", prerelease = true),
                releaseListEntry("v1.8.1"),
            ),
            UpdateChannel.PRERELEASE,
            requireNotNull(ReleaseVersion.parse(rc89)),
        )

        assertEquals("1.8.3-rc.91.684602f", best?.version.toString())
        assertEquals(UpdateChannel.PRERELEASE, best?.channel)
    }

    @Test
    fun `an install already on the stable is unaffected by the graduation rule`() {
        // The rule is only about stepping off a prerelease; a plain stable
        // install still gets the newest release, rc included.
        val best = selectBestRelease(
            releaseListJson(
                releaseListEntry("v1.8.3-rc.91.684602f", prerelease = true),
                releaseListEntry("v1.8.2"),
            ),
            UpdateChannel.PRERELEASE,
            requireNotNull(ReleaseVersion.parse("1.8.2")),
        )

        assertEquals("1.8.3-rc.91.684602f", best?.version.toString())
    }

    @Test
    fun `skipping the graduation falls back to the newest release`() {
        // 「忽略此版本」 on the stable shipment must not silence the prerelease
        // channel: the ranking result comes back, so newer builds still arrive.
        val json = releaseListJson(
            releaseListEntry("v1.8.3-rc.91.684602f", prerelease = true),
            releaseListEntry("v1.8.2"),
        )
        val current = requireNotNull(ReleaseVersion.parse(rc89))

        val skippedBest = selectBestRelease(json, UpdateChannel.PRERELEASE, current, skipVersion = "1.8.2")

        assertEquals("1.8.3-rc.91.684602f", skippedBest?.version.toString())
        assertEquals(UpdateChannel.PRERELEASE, skippedBest?.channel)
    }

    @Test
    fun `a graduation really is offered by the channel's own test`() {
        // The candidate has to pass `offers` as well; 1.8.2 > 1.8.2-rc.89 in
        // semver precedence, so no extra branch is needed in the gate.
        assertTrue(offers(metadata("1.8.2"), requireNotNull(ReleaseVersion.parse(rc89)), UpdateChannel.PRERELEASE))
        assertTrue(isStableGraduation(metadata("1.8.2"), requireNotNull(ReleaseVersion.parse(rc89))))
    }

    private fun releaseJson(
        apkUrl: String = "https://github.com/JunRutey/Meteor/releases/download/v0.9.0/app-release.apk",
        prerelease: Boolean = false,
        digest: String? = null,
        size: Long = 0L,
        tag: String = "v0.9.0",
    ): String {
        val digestValue = digest?.let { "\"$it\"" } ?: "null"
        return """
            {
              "tag_name": "$tag",
              "draft": false,
              "prerelease": $prerelease,
              "body": "## 新增\n\n- 更新弹窗显示更新日志",
              "assets": [
                {
                  "name": "app-release.apk",
                  "size": $size,
                  "digest": $digestValue,
                  "browser_download_url": "$apkUrl"
                }
              ]
            }
        """.trimIndent()
    }

    private fun releaseListEntry(
        tag: String,
        prerelease: Boolean = false,
        draft: Boolean = false,
        apk: Boolean = true,
    ): String {
        val assets = if (apk) {
            """
                {
                  "name": "meteor-$tag.apk",
                  "size": 1024,
                  "digest": null,
                  "browser_download_url": "https://github.com/JunRutey/Meteor/releases/download/$tag/meteor-$tag.apk"
                }
            """
        } else {
            ""
        }
        return """
            {
              "tag_name": "$tag",
              "draft": $draft,
              "prerelease": $prerelease,
              "body": "",
              "assets": [ $assets ]
            }
        """.trimIndent()
    }

    private fun releaseListJson(vararg entries: String): String =
        entries.joinToString(prefix = "[", postfix = "]", separator = ",\n")

    /**
     * Ranking wrapper for the cases that are about ranking alone.
     *
     * The install is pinned to a *stable* version on purpose: graduation
     * (ADR-082) only exists for an install running a prerelease, so these tests
     * keep testing exactly what they tested before it landed. The graduation
     * tests below pass their own [current].
     */
    private fun bestRelease(
        json: String,
        channel: UpdateChannel,
        current: String = "1.8.1",
        skipVersion: String? = null,
    ): ReleaseMetadata? = selectBestRelease(
        json = json,
        channel = channel,
        current = requireNotNull(ReleaseVersion.parse(current)),
        skipVersion = skipVersion,
    )
}
