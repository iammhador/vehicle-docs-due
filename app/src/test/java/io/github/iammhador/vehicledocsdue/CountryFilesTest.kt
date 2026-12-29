package io.github.iammhador.vehicledocsdue

import io.github.iammhador.vehicledocsdue.domain.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDate

class CountryFilesTest {
    private val all = File("src/main/assets/countries").listFiles { f -> f.extension == "json" }!!
        .map { it.nameWithoutExtension to CountryRules.parse(it.readText()) }
    private fun c(code: String) = all.first { it.first == code }.second
    private fun v(type: String, use: String = "private", reg: String? = null, year: Int? = null, region: String? = null, fuel: String = "petrol") =
        VehicleFacts(type, use, fuel, region, reg?.let(LocalDate::parse), year)

    @Test fun everyFileIsSound() {
        assertTrue(all.size >= 31)
        for ((file, c) in all) {
            assertEquals(file, c.code)
            assertTrue(file, c.status in setOf("ready", "confirm", "none"))
            assertTrue(file, c.names["en"]!!.isNotBlank())
            java.util.Currency.getInstance(c.currency)
            assertEquals("$file ids", c.papers.size, c.papers.map { it.id }.distinct().size)
            for (p in c.papers) for (r in p.rules) {
                val at = "$file ${p.id}"
                r.vehicles?.forEach { k -> assertTrue("$at $k", VehicleType.entries.any { it.key == k }) }
                r.uses?.forEach { k -> assertTrue("$at $k", VehicleUse.entries.any { it.key == k }) }
                r.fuels?.forEach { k -> assertTrue("$at $k", Fuel.entries.any { it.key == k }) }
                r.regions?.forEach { assertTrue("$at $it", it in c.regions) }
                if (r.firstMonths != null || r.later.isNotEmpty()) {
                    assertTrue("$at needs a source", r.source!!.startsWith("https://"))
                    assertTrue("$at grade", r.grade in setOf("A", "B"))
                    assertNotEquals(at, "none", c.status)
                }
                if (r.later.isNotEmpty()) assertNull(at, r.later.last().untilAgeYears)
            }
            for (t in VehicleType.entries) for (u in VehicleUse.entries) CountryRules.suggestions(c, v(t.key, u.key))
        }
    }

    @Test fun bangladesh() {
        val bd = c("BD")
        val car = CountryRules.ruleFor(bd, "fitness", v("car", year = 2024))!!
        assertEquals(60, car.firstMonths); assertEquals(24, car.later.single().months)
        val truck = CountryRules.ruleFor(bd, "fitness", v("truck", "commercial"))!!
        assertEquals(12, truck.firstMonths)
        // Road Transport Rules 2022, rule 54(1): only motorcycles run for hire need it.
        assertNull(CountryRules.ruleFor(bd, "fitness", v("motorcycle")))
        assertEquals(12, CountryRules.ruleFor(bd, "fitness", v("motorcycle", "commercial"))!!.later.single().months)
        assertEquals(12, CountryRules.ruleFor(bd, "fitness", v("trailer", "commercial"))!!.later.single().months)
        val tax = CountryRules.ruleFor(bd, "taxtoken", v("motorcycle"))!!
        assertEquals(4, tax.maxRenewals)
        // Registered 2020: instalments fall due in 2022, 2024, 2026 and 2028, and the last one ends in 2030.
        val bikeFacts = v("motorcycle", reg = "2020-03-01")
        assertEquals(LocalDate.parse("2028-03-01"), CountryRules.nextDue(tax, bikeFacts, LocalDate.parse("2026-03-01")))
        assertFalse(CountryRules.isLastPayment(tax, bikeFacts, LocalDate.parse("2026-03-01")))
        assertNull(CountryRules.nextDue(tax, bikeFacts, LocalDate.parse("2028-03-01")))
        assertTrue(CountryRules.isLastPayment(tax, bikeFacts, LocalDate.parse("2028-03-01")))
        // Without the registration date we cannot know which instalment it is, so nothing is guessed.
        assertNull(CountryRules.nextDue(tax, v("motorcycle"), LocalDate.parse("2026-03-01")))
    }

    @Test fun ageBandsInSpain() {
        val r = CountryRules.ruleFor(c("ES"), "itv", v("car", reg = "2018-05-10"))!!
        val f = v("car", reg = "2018-05-10")
        assertEquals(24, CountryRules.laterMonths(r, f, LocalDate.parse("2024-05-10")))
        assertEquals(12, CountryRules.laterMonths(r, f, LocalDate.parse("2029-05-10")))
        assertEquals(LocalDate.parse("2022-05-10"), CountryRules.firstDue(r, f, LocalDate.parse("2020-01-01")))
        assertNull("a first date in the past is not suggested", CountryRules.firstDue(r, f, LocalDate.parse("2026-01-01")))
    }

    @Test fun northernIrelandDiffers() {
        val gb = c("GB")
        assertEquals(36, CountryRules.ruleFor(gb, "mot", v("car", region = "GB"))!!.firstMonths)
        assertEquals(48, CountryRules.ruleFor(gb, "mot", v("car", region = "NI"))!!.firstMonths)
    }

    /** A translation must not change a rule: the same numbers in the same order, in any digits. */
    @Test fun translatedNotesKeepTheNumbers() {
        fun numbers(t: String) = Regex("\\p{Nd}+").findAll(t).map { m -> m.value.map { Character.digit(it, 10) }.joinToString("") }.toList().sorted()
        for ((file, c) in all) for (p in c.papers) for (r in p.rules) for ((lang, text) in r.note)
            assertEquals("$file ${p.id} $lang: $text", numbers(r.note["en"]!!), numbers(text))
        fun full(code: String, lang: String) = c(code).papers.all { p -> p.names[lang] != null && p.rules.all { it.note.isEmpty() || it.note[lang] != null } }
        assertTrue(full("BD", "bn")); assertTrue(full("IN", "hi"))
        for (x in listOf("SA", "AE", "KW", "QA", "EG")) assertTrue(x, full(x, "ar"))
    }
    @org.junit.Test fun theSimDecidesTheCountry() {
        val known = setOf("BD", "US")
        org.junit.Assert.assertEquals("BD", io.github.iammhador.vehicledocsdue.ui.pickCountry(listOf("BD", "US"), known))
        org.junit.Assert.assertEquals("a Finnish SIM in a phone set to American English", "XX", io.github.iammhador.vehicledocsdue.ui.pickCountry(listOf("FI", "US"), known))
        org.junit.Assert.assertEquals("XX", io.github.iammhador.vehicledocsdue.ui.pickCountry(emptyList(), known))
    }
}
