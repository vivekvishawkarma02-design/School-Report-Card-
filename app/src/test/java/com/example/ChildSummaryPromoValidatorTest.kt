package com.example

import com.example.domain.ChildSummaryLocalSchemaValidator
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ChildSummaryPromoValidatorTest {

    private fun resolveRepoRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(6) {
            if (File(dir, "tests/fixtures/childsummary-real-promo-carry.json").exists()) {
                return dir
            }
            dir = dir.parentFile ?: return@repeat
        }
        error("Could not locate tests/fixtures from ${System.getProperty("user.dir")}")
    }

    private fun jsonObjectToMap(obj: JSONObject): Map<String, Any> {
        val result = linkedMapOf<String, Any>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = obj.get(k)
            if (v != JSONObject.NULL) {
                result[k] = convertJsonValue(v)
            }
        }
        return result
    }

    private fun convertJsonValue(value: Any): Any = when (value) {
        is JSONObject -> jsonObjectToMap(value)
        is JSONArray -> (0 until value.length()).map { idx ->
            val el = value.get(idx)
            if (el == JSONObject.NULL) "" else convertJsonValue(el)
        }
        else -> value
    }

    @Test
    fun `real promo-carry and standard fixtures pass ChildSummaryLocalSchemaValidator`() {
        val root = resolveRepoRoot()
        val fixtureFiles = listOf(
            "childsummary-real-promo-carry.json",
            "childsummary-real-small.json",
            "childsummary-real-medium.json",
            "childsummary-real-max-engine.json"
        )
        for (name in fixtureFiles) {
            val raw = File(root, "tests/fixtures/$name").readText(Charsets.UTF_8)
            val payload = jsonObjectToMap(JSONObject(raw))
            val orgId = payload["orgId"].toString()
            val childKey = payload["childKey"].toString()
            val result = ChildSummaryLocalSchemaValidator.validate(orgId, childKey, payload)
            assertTrue(
                "$name must pass ChildSummaryLocalSchemaValidator (failed: ${result.failureReasonEn})",
                result.valid
            )
        }
    }

    @Test
    fun `promotedToChildKey is accepted while unknown or oversized promo keys remain rejected`() {
        val root = resolveRepoRoot()
        val raw = File(root, "tests/fixtures/childsummary-real-promo-carry.json").readText(Charsets.UTF_8)
        val basePayload = jsonObjectToMap(JSONObject(raw))
        val orgId = basePayload["orgId"].toString()
        val childKey = basePayload["childKey"].toString()

        assertTrue(
            setOf("studentRootId", "promotedFromChildKey", "promotedToChildKey")
                .all { it in ChildSummaryLocalSchemaValidator.OPTIONAL_TOP_LEVEL_KEYS }
        )

        val withPromotedTo = basePayload.toMutableMap().apply {
            this["promotedToChildKey"] = "stu_demo_next_2028"
        }
        assertTrue(ChildSummaryLocalSchemaValidator.validate(orgId, childKey, withPromotedTo).valid)

        val withUnknownKey = basePayload.toMutableMap().apply {
            this["unknownPromoField"] = "disallowed"
        }
        val unknownRes = ChildSummaryLocalSchemaValidator.validate(orgId, childKey, withUnknownKey)
        assertFalse("Unknown top-level keys must remain rejected", unknownRes.valid)

        val withOversizedRoot = basePayload.toMutableMap().apply {
            this["studentRootId"] = "r".repeat(129)
        }
        val sizeRes = ChildSummaryLocalSchemaValidator.validate(orgId, childKey, withOversizedRoot)
        assertFalse("Oversized >128 char studentRootId must be rejected", sizeRes.valid)
    }
}
