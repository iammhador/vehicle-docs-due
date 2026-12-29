package io.github.iammhador.vehicledocsdue

import io.github.iammhador.vehicledocsdue.backup.*
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import kotlin.random.Random

class BackupCryptoTest {
    @org.junit.Test fun cleaningUpKeepsAnOlderCopy() {
        // One backup a day for 40 days: at the end there are the newest two, one from this week and one older than a week.
        val start = java.time.LocalDate.parse("2027-01-01"); var files = listOf<String>()
        for (d in 0L..40L) { val day = start.plusDays(d); files = files + "auto-x-$day-120000.vddbackup"; files = files - Backups.toDelete(files, day).toSet() }
        val days = files.map { java.time.LocalDate.parse(it.substring(7, 17)) }.sortedDescending(); val today = start.plusDays(40)
        org.junit.Assert.assertEquals(listOf(today, today.minusDays(1)), days.take(2))
        org.junit.Assert.assertTrue(days.any { it <= today.minusDays(7) && it >= today.minusDays(16) }); org.junit.Assert.assertTrue(days.size <= 4)
        // Many edits on one day do not push out the older copy, and files we do not know are left alone.
        repeat(9) { files = files + "auto-x-$today-13000$it.vddbackup"; files = files - Backups.toDelete(files, today).toSet() }
        org.junit.Assert.assertTrue(files.any { java.time.LocalDate.parse(it.substring(7, 17)) <= today.minusDays(7) })
        org.junit.Assert.assertTrue(Backups.toDelete(listOf("holiday.jpg"), today).isEmpty())
    }

    private val pw = "পাসওয়ার্ড 123"
    private fun lock(data: ByteArray): ByteArray = ByteArrayOutputStream().also { o ->
        BackupCrypto.encrypting(o, pw.toCharArray(), 1000).use { it.write(data) }
    }.toByteArray()
    private fun open(b: ByteArray, p: String = pw) = BackupCrypto.decrypting(b.inputStream(), p.toCharArray()).use { it.readBytes() }

    @Test fun roundTripAtChunkEdges() {
        for (n in listOf(0, 1, 65535, 65536, 65537, 131072, 300_000)) {
            val data = Random(n).nextBytes(n)
            assertArrayEquals("size $n", data, open(lock(data)))
        }
    }
    @Test(expected = WrongPasswordException::class) fun wrongPassword() { open(lock(ByteArray(10)), "nope") }
    @Test(expected = DamagedBackupException::class) fun notABackup() { open(ByteArray(500)) }
    @Test(expected = NewerBackupException::class) fun newerFile() { open(lock(ByteArray(5)).also { it[4] = 9 }) }

    @Test fun everyCutIsNoticed() {
        val b = lock(Random(1).nextBytes(140_000))
        for (cut in listOf(0, 3, 20, 40, 90, 70_000, 131_200, b.size - 1)) {
            try { open(b.copyOf(cut)); fail("cut at $cut passed") } catch (e: DamagedBackupException) { }
        }
    }
    /** The check after writing reuses the key. It must still see any damage, also in the salt and the rounds. */
    @Test fun theQuickCheckNoticesEveryChange() {
        val data = Random(3).nextBytes(500); val o = ByteArrayOutputStream(); val w = BackupCrypto.encrypting(o, pw.toCharArray(), 1000); w.use { it.write(data) }
        val b = o.toByteArray(); assertArrayEquals(data, BackupCrypto.checking(b.inputStream(), w).use { it.readBytes() })
        for (i in b.indices) {
            val bad = b.copyOf().also { it[i] = (it[i].toInt() xor 1).toByte() }
            try { BackupCrypto.checking(bad.inputStream(), w).use { it.readBytes() }; fail("change at $i passed") } catch (e: Exception) { }
        }
    }
    @Test fun changedByteIsNoticed() {
        val b = lock(Random(2).nextBytes(100_000)); b[b.size - 30] = (b[b.size - 30] + 1).toByte()
        try { open(b); fail() } catch (e: DamagedBackupException) { }
    }
}
