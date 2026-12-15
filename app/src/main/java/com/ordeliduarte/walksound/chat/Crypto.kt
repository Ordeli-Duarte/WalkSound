package com.ordeliduarte.walksound.chat

import android.util.Base64
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Par de chaves de curva elíptica P-256. */
class Keys(val publicKey: ByteArray, val privateKey: ByteArray)

/**
 * Criptografia do chat, só com as bibliotecas do próprio Android:
 *  - ECDH P-256 para combinar uma chave por mensagem (chave efêmera do remetente + chave pública do destinatário);
 *  - HKDF-SHA256 para derivar a chave;
 *  - AES-256-GCM para cifrar e autenticar.
 * Cada mensagem é cifrada duas vezes: uma para o destinatário e uma para quem enviou.
 */
object Crypto {

    private val random = SecureRandom()

    // Alfabeto Crockford (sem I, L, O, U): 32 símbolos = 5 bits por letra
    private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    private val SALT = "walksound-v1".toByteArray()
    private const val EPH_LEN = 91 // tamanho fixo de uma chave pública P-256 em X.509

    // ---------- ID e chave de acesso ----------

    /** ID de 12 dígitos (o primeiro nunca é zero). */
    fun randomId(): String {
        val sb = StringBuilder()
        sb.append(1 + random.nextInt(9))
        repeat(11) { sb.append(random.nextInt(10)) }
        return sb.toString()
    }

    fun formatId(id: String): String = id.chunked(4).joinToString(" ")

    /** Chave de acesso de 20 símbolos (100 bits), por exemplo "7K3QZ-9XH2M-D4PWT-8RNVB". */
    fun randomAccessKey(): String {
        val sb = StringBuilder()
        repeat(20) { sb.append(ALPHABET[random.nextInt(32)]) }
        return sb.toString().chunked(5).joinToString("-")
    }

    /** Aceita com ou sem hífens, em maiúsculas ou minúsculas. Devolve null se for inválida. */
    fun normalizeKey(input: String): String? {
        val cleaned = input.uppercase()
            .filter { it != '-' && !it.isWhitespace() }
            .replace('O', '0')
            .replace('I', '1')
            .replace('L', '1')
        return if (cleaned.length == 20 && cleaned.all { it in ALPHABET }) cleaned else null
    }

    // ---------- Derivações ----------

    private fun hmac(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data)
    }

    /** HKDF-SHA256 (RFC 5869) para até 32 bytes. */
    private fun hkdf(ikm: ByteArray, salt: ByteArray, info: ByteArray): ByteArray {
        val prk = hmac(salt, ikm)
        return hmac(prk, info + byteArrayOf(1))
    }

    /** Senha usada no login do servidor, derivada da chave de acesso (o servidor nunca vê a chave). */
    fun authPassword(normalizedKey: String): String =
        Base64.encodeToString(
            hkdf(normalizedKey.toByteArray(), SALT, "auth".toByteArray()),
            Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING
        )

    private fun wrapKey(normalizedKey: String): ByteArray =
        hkdf(normalizedKey.toByteArray(), SALT, "wrap".toByteArray())

    // ---------- Chaves ----------

    fun newKeys(): Keys {
        val generator = KeyPairGenerator.getInstance("EC")
        generator.initialize(ECGenParameterSpec("secp256r1"))
        val pair = generator.generateKeyPair()
        return Keys(pair.public.encoded, pair.private.encoded)
    }

    /** Guarda a chave privada cifrada com a chave de acesso (é o que vai para o servidor). */
    fun wrapPrivate(privateKey: ByteArray, normalizedKey: String): String =
        b64(aesEncrypt(wrapKey(normalizedKey), privateKey, "vault".toByteArray()))

    fun unwrapPrivate(wrapped: String, normalizedKey: String): ByteArray? = try {
        aesDecrypt(wrapKey(normalizedKey), b64d(wrapped), "vault".toByteArray())
    } catch (e: Exception) {
        null
    }

    // ---------- Mensagens ----------

    /** Cifra para um destinatário. O resultado é texto (base64) pronto para guardar. */
    fun encryptFor(plaintext: ByteArray, recipientPublic: ByteArray, aad: ByteArray): String {
        val generator = KeyPairGenerator.getInstance("EC")
        generator.initialize(ECGenParameterSpec("secp256r1"))
        val ephemeral = generator.generateKeyPair()
        val recipient = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(recipientPublic))
        val secret = ecdh(ephemeral.private, recipient)
        val ephemeralPublic = ephemeral.public.encoded
        val key = hkdf(secret, ephemeralPublic, "msg".toByteArray())
        return b64(ephemeralPublic + aesEncrypt(key, plaintext, aad))
    }

    /** Abre uma mensagem. Devolve null se não for para você, se foi adulterada ou se o contexto não bate. */
    fun decrypt(box: String, myPrivate: ByteArray, aad: ByteArray): ByteArray? = try {
        val data = b64d(box)
        val ephemeralPublic = data.copyOfRange(0, EPH_LEN)
        val sender = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(ephemeralPublic))
        val mine = KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(myPrivate))
        val secret = ecdh(mine, sender)
        val key = hkdf(secret, ephemeralPublic, "msg".toByteArray())
        aesDecrypt(key, data.copyOfRange(EPH_LEN, data.size), aad)
    } catch (e: Exception) {
        null
    }

    /** Código de segurança: igual nos dois celulares se as chaves forem as mesmas. */
    fun safetyCode(publicA: ByteArray, publicB: ByteArray): String {
        val ordered = listOf(publicA, publicB).sortedBy { b64(it) }
        val digest = MessageDigest.getInstance("SHA-256").digest(ordered[0] + ordered[1])
        return digest.take(15).joinToString("") { "%02X".format(it) }.chunked(5).joinToString(" ")
    }

    // ---------- Grupos (uma chave compartilhada) ----------

    fun newGroupKey(): ByteArray = ByteArray(32).also { random.nextBytes(it) }

    fun seal(key: ByteArray, plaintext: ByteArray, aad: ByteArray): String = b64(aesEncrypt(key, plaintext, aad))

    fun unseal(key: ByteArray, box: String, aad: ByteArray): ByteArray? = try {
        aesDecrypt(key, b64d(box), aad)
    } catch (e: Exception) {
        null
    }

    // ---------- Peças ----------

    private fun ecdh(priv: java.security.PrivateKey, pub: java.security.PublicKey): ByteArray {
        val agreement = KeyAgreement.getInstance("ECDH")
        agreement.init(priv)
        agreement.doPhase(pub, true)
        return agreement.generateSecret()
    }

    private fun aesEncrypt(key: ByteArray, plaintext: ByteArray, aad: ByteArray): ByteArray {
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        cipher.updateAAD(aad)
        return iv + cipher.doFinal(plaintext)
    }

    private fun aesDecrypt(key: ByteArray, data: ByteArray, aad: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, data.copyOfRange(0, 12)))
        cipher.updateAAD(aad)
        return cipher.doFinal(data, 12, data.size - 12)
    }

    fun b64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)
    fun b64d(text: String): ByteArray = Base64.decode(text, Base64.NO_WRAP)
}
