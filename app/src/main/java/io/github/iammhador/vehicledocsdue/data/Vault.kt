package io.github.iammhador.vehicledocsdue.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class FileTooLargeException : Exception()

/**
 * Encrypted storage for paper photos and PDFs (AES-256-GCM).
 * A random data key does the work; Android Keystore only locks that data key, because Keystore is slow
 * on large files. The Keystore key never leaves this phone, so backups use the person's password instead.
 */
class Vault(private val context: Context) {
    val dir = File(context.filesDir, "papers").apply { mkdirs() }
    private val keyFile = File(context.filesDir, "vault.key")
    private val random = SecureRandom()
    private val dataKey: SecretKey by lazy { loadKey() }

    private fun keystoreKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        // Photos were locked with a key before. Some phones say "no key" for a moment, and a new one would shut the old photos for ever.
        if (keyFile.exists()) repeat(5) { Thread.sleep(200); (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it } }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build())
            generateKey()
        }
    }

    private fun loadKey(): SecretKey {
        val master = keystoreKey()
        if (keyFile.exists()) try {
            val b = keyFile.readBytes()
            val c = Cipher.getInstance(ALG).apply { init(Cipher.DECRYPT_MODE, master, GCMParameterSpec(128, b, 0, 12)) }
            return SecretKeySpec(c.doFinal(b, 12, b.size - 12), "AES")
        } catch (e: javax.crypto.AEADBadTagException) {
            // The phone lost its Keystore key and made a new one. The old photos cannot be opened again, but a
            // restore must still work, so start a new data key. The old file is kept, never deleted.
            keyFile.renameTo(File(keyFile.path + ".old"))
        }
        val raw = ByteArray(32).also(random::nextBytes)
        val c = Cipher.getInstance(ALG).apply { init(Cipher.ENCRYPT_MODE, master) }
        writeSafely(keyFile, c.iv + c.doFinal(raw))
        return SecretKeySpec(raw, "AES")
    }

    fun seal(plain: ByteArray): ByteArray {
        val iv = ByteArray(12).also(random::nextBytes)
        val c = Cipher.getInstance(ALG).apply { init(Cipher.ENCRYPT_MODE, dataKey, GCMParameterSpec(128, iv)) }
        val out = ByteArray(12 + c.getOutputSize(plain.size)); iv.copyInto(out)
        c.doFinal(plain, 0, plain.size, out, 12)
        return out
    }

    fun unseal(b: ByteArray): ByteArray =
        Cipher.getInstance(ALG).apply { init(Cipher.DECRYPT_MODE, dataKey, GCMParameterSpec(128, b, 0, 12)) }.doFinal(b, 12, b.size - 12)

    fun file(id: String): File { require(ID.matches(id)); return File(dir, id) }
    fun put(id: String, plain: ByteArray) = writeSafely(file(id), seal(plain))
    fun get(id: String): ByteArray? = try { file(id).takeIf { it.exists() }?.let { unseal(it.readBytes()) } } catch (e: Exception) { null }
    fun delete(id: String) { file(id).delete() }

    /** Removes files that no row points to, for example after a crash between two steps. */
    fun sweep(keep: Set<String>) {
        val old = System.currentTimeMillis() - 24 * 3_600_000L
        dir.listFiles()?.filter { it.name !in keep && it.lastModified() < old }?.forEach { it.delete() }
    }
    /** Readable copies made for another app. The daily check calls this too, so they go even when the app stays closed. */
    fun sweepShared() { val old = System.currentTimeMillis() - 24 * 3_600_000L; File(context.cacheDir, "shared").listFiles()?.filter { it.lastModified() < old }?.forEach { it.delete() } }

    /** Takes over a file that is already encrypted, from a backup. */
    fun putSealed(id: String, from: File) = writeSafely(file(id)) { o -> from.inputStream().use { it.copyTo(o) } }

    private fun writeSafely(f: File, b: ByteArray) = writeSafely(f) { it.write(b) }
    /** The old file stays whole until the new one is complete, also when Android stops the app half way. */
    private fun writeSafely(f: File, write: (java.io.OutputStream) -> Unit) {
        val t = File(f.parentFile, f.name + ".tmp")
        try {
            t.outputStream().use { write(it); it.fd.sync() }
            if (!t.renameTo(f)) throw java.io.IOException("rename failed")
        } catch (e: Exception) { t.delete(); throw e } // on a full phone a half-written file must not take more room
    }

    /** Reads a picked file. Photos are turned upright and made smaller; PDFs are kept as they are. */
    fun import(uri: Uri): Pair<String, ByteArray> {
        val mime = context.contentResolver.getType(uri) ?: ""
        // Through a short-lived private file, because a large photo would not fit in memory on a small phone.
        val temp = File.createTempFile("import", null, File(context.cacheDir, "shared").apply { mkdirs() }) // a place that is swept
        try {
            context.contentResolver.openInputStream(uri)!!.use { i -> temp.outputStream().use { o ->
                val buf = ByteArray(32 * 1024); var all = 0L
                while (true) { val n = i.read(buf); if (n < 0) break; all += n; if (all > MAX_PHOTO) throw FileTooLargeException(); o.write(buf, 0, n) }
            } }
            if (mime == "application/pdf" || temp.inputStream().use { val h = ByteArray(4); it.read(h) == 4 && h.startsWith("%PDF") }) {
                if (temp.length() > MAX_PDF) throw FileTooLargeException()
                return "application/pdf" to temp.readBytes()
            }
            val bmp = onWhite(decodeFile(temp, 12_000, STORED_PIXELS) ?: throw java.io.IOException("not a picture"))
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
            return "image/jpeg" to out.toByteArray()
        } finally { temp.delete() }
    }

    companion object {
        private const val ALIAS = "vault"
        private const val ALG = "AES/GCM/NoPadding"
        /** The most one file in a backup may hold. New files are kept smaller, see below. */
        const val MAX_BYTES = 25 * 1024 * 1024
        const val MAX_PDF = 10L * 1024 * 1024
        private const val MAX_PHOTO = 60L * 1024 * 1024 // made smaller before it is stored
        /** A photo keeps about 1900 x 2600 dots. Counted as an area, so a long screenshot stays wide enough to read. */
        private const val STORED_PIXELS = 5_000_000L
        val ID = Regex("[0-9a-fA-F-]{36}")

        private fun ByteArray.startsWith(s: String) = size >= s.length && s.indices.all { this[it] == s[it].code.toByte() }

        fun InputStream.readLimited(max: Int): ByteArray {
            val out = ByteArrayOutputStream(); val buf = ByteArray(32 * 1024)
            while (true) {
                val n = read(buf); if (n < 0) break
                if (out.size() + n > max) throw FileTooLargeException()
                out.write(buf, 0, n)
            }
            return out.toByteArray()
        }

        fun decode(b: ByteArray, maxSide: Int, maxPixels: Long = Long.MAX_VALUE): Bitmap? = safely {
            if (Build.VERSION.SDK_INT >= 28) decodeNew(ImageDecoder.createSource(java.nio.ByteBuffer.wrap(b)), maxSide, maxPixels)
            else decodeOld(maxSide, maxPixels, { BitmapFactory.decodeByteArray(b, 0, b.size, it) }, { ExifInterface(b.inputStream()) })
        }
        fun decodeFile(f: File, maxSide: Int, maxPixels: Long = Long.MAX_VALUE): Bitmap? = safely {
            if (Build.VERSION.SDK_INT >= 28) decodeNew(ImageDecoder.createSource(f), maxSide, maxPixels)
            else decodeOld(maxSide, maxPixels, { BitmapFactory.decodeFile(f.path, it) }, { ExifInterface(f.path) })
        }
        /** How much smaller a picture must be: 1 or less. */
        private fun scale(w: Int, h: Int, maxSide: Int, maxPixels: Long) = minOf(1.0, maxSide.toDouble() / maxOf(w, h), Math.sqrt(maxPixels.toDouble() / (w.toLong() * h)))
        private fun side(of: Int, scale: Double) = maxOf(1, (of * scale).toInt())
        /** JPEG has no see-through parts: without this, black words on nothing would become black on black. */
        private fun onWhite(b: Bitmap): Bitmap = if (!b.hasAlpha()) b else Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888).also { android.graphics.Canvas(it).apply { drawColor(android.graphics.Color.WHITE); drawBitmap(b, 0f, 0f, null) } }
        private fun safely(work: () -> Bitmap?): Bitmap? = try { work() } catch (e: Exception) { null } catch (e: OutOfMemoryError) { null }

        @androidx.annotation.RequiresApi(28)
        private fun decodeNew(source: ImageDecoder.Source, maxSide: Int, maxPixels: Long): Bitmap = ImageDecoder.decodeBitmap(source) { d, info, _ ->
            val k = scale(info.size.width, info.size.height, maxSide, maxPixels)
            if (k < 1) d.setTargetSize(side(info.size.width, k), side(info.size.height, k))
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }

        private fun decodeOld(maxSide: Int, maxPixels: Long, read: (BitmapFactory.Options) -> Bitmap?, exif: () -> ExifInterface): Bitmap? {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            read(o)
            var s = 1
            if (o.outWidth <= 0 || o.outHeight <= 0) return null
            // Reads at a half, a quarter and so on, but never much smaller than wanted. The rest is done below.
            while (scale(o.outWidth / s, o.outHeight / s, maxSide, maxPixels) < 0.66) s *= 2
            // Android 7 keeps pictures in the app's own small memory: try again at half the size.
            while (true) try {
                val big = read(BitmapFactory.Options().apply { inSampleSize = s }) ?: return null
                val k = scale(big.width, big.height, maxSide, maxPixels)
                val bmp = if (k < 1) Bitmap.createScaledBitmap(big, side(big.width, k), side(big.height, k), true) else big
                val turn = when (exif().getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) { 3 -> 180f; 6 -> 90f; 8 -> 270f; else -> 0f }
                return if (turn == 0f) bmp else Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(turn) }, true)
            } catch (e: OutOfMemoryError) { if (s >= 16) throw e; s *= 2 }
        }
    }
}
