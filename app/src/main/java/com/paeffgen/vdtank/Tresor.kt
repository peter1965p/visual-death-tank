package com.paeffgen.vdtank

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Datenbank-Zugang; das Passwort liegt nur verschlüsselt (AES-GCM, Schlüssel im Android Keystore) auf dem Gerät. */
object Tresor {
    private fun ablage(c: Context) = c.getSharedPreferences("datenbank", Context.MODE_PRIVATE)

    private fun schluessel(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey("vdtank-db", null) as SecretKey?)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder("vdtank-db", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }

    fun speichern(c: Context, z: Zugang) {
        val e = ablage(c).edit().putString("host", z.host).putInt("port", z.port).putString("db", z.datenbank).putString("user", z.benutzer)
        val chiffre = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, schluessel()) }
        val geheim = chiffre.iv + chiffre.doFinal(z.passwort.toByteArray())
        e.putString("geheim", Base64.encodeToString(geheim, Base64.NO_WRAP)).apply()
    }

    fun holen(c: Context): Zugang? = runCatching {
        val a = ablage(c)
        val roh = Base64.decode(a.getString("geheim", null) ?: return null, Base64.NO_WRAP)
        val chiffre = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, schluessel(), GCMParameterSpec(128, roh, 0, 12)) }
        Zugang(a.getString("host", "")!!, a.getInt("port", 5432), a.getString("db", "")!!, a.getString("user", "")!!,
            String(chiffre.doFinal(roh, 12, roh.size - 12)))
    }.getOrNull()
}
