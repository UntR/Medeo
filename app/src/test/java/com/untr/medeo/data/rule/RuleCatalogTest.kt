package com.untr.medeo.data.rule

import com.squareup.moshi.Moshi
import com.untr.medeo.data.api.VodSource
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleCatalogTest {
    private val entry = RuleEntry("dbzy", "CMS", RuleKind.CMS, "1.0.0", 1, lastUpdate = 10)
    private val rule = RuleSource(
        schemaVersion = 1,
        id = entry.id,
        name = entry.name,
        kind = entry.kind,
        version = entry.version,
        apiLevel = entry.apiLevel,
        cms = CmsRuleConfig("https://example.com/api.php/provide/vod"),
        resolver = RuleResolver("direct")
    )

    @Test
    fun validatesRuleAndChecksIndexMetadata() {
        val source = rule.toVodSource(9, entry)
        assertEquals(rule.cms.baseUrl, source.baseUrl)
        assertEquals(entry.version, source.ruleVersion)
        assertTrue(source.isRemote)
        assertThrows(IllegalArgumentException::class.java) { rule.toVodSource(9, entry.copy(version = "2")) }
        assertThrows(IllegalArgumentException::class.java) {
            rule.copy(cms = CmsRuleConfig("file:///test")).toVodSource(9)
        }
        assertThrows(IllegalArgumentException::class.java) {
            rule.copy(resolver = RuleResolver("webview")).toVodSource(9)
        }
    }

    @Test
    fun validatesIndexAndSeparatesUnsupportedRules() {
        RuleIndex(1, 10, listOf(entry)).validate()
        assertThrows(IllegalArgumentException::class.java) { RuleIndex(1, 10, listOf(entry, entry)).validate() }
        assertThrows(IllegalArgumentException::class.java) {
            RuleIndex(1, 10, listOf(entry.copy(id = "../dbzy"))).validate()
        }
        assertTrue(entry.isCompatible(9))
        assertFalse(entry.copy(kind = RuleKind.API).isCompatible(9))
        assertFalse(entry.copy(apiLevel = 2).isCompatible(9))
        assertFalse(entry.copy(minAppVersion = 10).isCompatible(9))
    }

    @Test
    fun verifiesRawDigestAndResolvesRelativeRuleOnSameHost() {
        val hashed = entry.copy(sha256 = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
        hashed.verify("abc".toByteArray())
        assertThrows(IllegalArgumentException::class.java) { hashed.verify("abc\n".toByteArray()) }
        assertEquals(
            "https://rules.example/catalog/cms/dbzy.json",
            entry.url("https://rules.example/catalog/index.json?token=abc".toHttpUrl()).toString()
        )
        assertEquals(
            "https://rules.example/cms/dbzy.json",
            entry.url("https://rules.example/index.json".toHttpUrl()).toString()
        )
    }

    @Test
    fun reportsNewChangedDeprecatedAndRemovedRules() {
        val deprecated = entry.copy(id = "old")
        val removed = entry.copy(id = "gone")
        val added = entry.copy(id = "new")
        val updated = entry.copy(version = "1.1.0")
        val diff = ruleDiff(
            RuleIndex(1, 11, listOf(updated, deprecated.copy(deprecated = true), added)),
            InstalledRuleSet(emptyList(), RuleIndex(1, 10, listOf(entry, deprecated, removed)))
        )
        assertEquals(listOf(added), diff.added)
        assertEquals(listOf(updated), diff.updated)
        assertEquals(listOf("old"), diff.deprecated.map { it.id })
        assertEquals(listOf("gone"), diff.removedIds)
    }

    @Test
    fun onlyNewSourcesGetDefaultEnabled() {
        val known = VodSource("dbzy", "Known", rule.cms.baseUrl, true)
        val added = known.copy(id = "new")
        val disabled = known.copy(id = "other", defaultEnabled = false)
        assertEquals(setOf("new"), newlyEnabledSourceIds(listOf(known, added, disabled), setOf(known.id)))
    }

    @Test
    fun installedSnapshotRoundTripsThroughPersistenceJson() {
        val adapter = Moshi.Builder().build().adapter(InstalledRuleSet::class.java)
        val index = RuleIndex(1, 10, listOf(entry))
        val installed = InstalledRuleSet(listOf(rule.toVodSource(9, entry)), index)
        assertEquals(installed, adapter.fromJson(adapter.toJson(installed)))
    }
}
