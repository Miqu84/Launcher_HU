package de.miqu.launcher.phone

import android.util.Base64
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Verschlüsselung der Zeilen zwischen Handy und Launcher (AES-GCM, Schlüssel aus dem Koppelcode). */
object Crypt {
    private val rnd = SecureRandom()

    fun normalize(code: String): String = code.uppercase().filter { it.isLetterOrDigit() }

    fun key(code: String): SecretKeySpec {
        val spec = PBEKeySpec(normalize(code).toCharArray(), "MiQuNotify-v1".toByteArray(), 12000, 256)
        val k = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return SecretKeySpec(k, "AES")
    }

    fun enc(key: SecretKeySpec, plain: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        val iv = ByteArray(12)
        rnd.nextBytes(iv)
        c.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val ct = c.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(iv + ct, Base64.NO_WRAP)
    }

    /** Entschlüsselt eine Zeile; bei falschem Code oder verändertem Inhalt null. */
    fun dec(key: SecretKeySpec, line: String): String? = try {
        val raw = Base64.decode(line.trim(), Base64.NO_WRAP)
        if (raw.size < 29) {
            null
        } else {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, raw.copyOfRange(0, 12)))
            String(c.doFinal(raw, 12, raw.size - 12), Charsets.UTF_8)
        }
    } catch (e: Exception) {
        null
    }
}

