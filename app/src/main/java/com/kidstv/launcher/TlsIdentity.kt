package com.kidstv.launcher

import android.util.Base64
import android.util.Log
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.BasicConstraints
import org.bouncycastle.asn1.x509.ExtendedKeyUsage
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.asn1.x509.GeneralName
import org.bouncycastle.asn1.x509.GeneralNames
import org.bouncycastle.asn1.x509.GeneralSubtree
import org.bouncycastle.asn1.x509.KeyPurposeId
import org.bouncycastle.asn1.x509.KeyUsage
import org.bouncycastle.asn1.x509.NameConstraints
import org.bouncycastle.cert.X509v3CertificateBuilder
import org.bouncycastle.cert.jcajce.JcaX509ExtensionUtils
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.math.BigInteger
import java.net.Socket
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Principal
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.X509ExtendedKeyManager

/**
 * The certificates behind the HTTPS admin page. The box makes its own certificate authority once
 * and keeps it in [file]; parents install its public certificate on their phones. The server
 * certificate signed by it lives in memory only and is replaced whenever the box's address changes
 * or the certificate nears its end, which phones do not notice.
 *
 * Many boxes have no battery behind their clock and start in the past until they reach a time server.
 * [notBefore] is a moment known to have passed, so that phones accept the certificate in the meantime.
 */
class TlsIdentity(private val file: File, private val notBefore: Long, private val address: () -> String?) {
    companion object {
        private const val TAG = "KidsTV"
        private const val ALIAS = "tv"
        private const val SIGNATURE = "SHA256withECDSA"

        // Fixed dates, so that a clock that is wrong when the authority is made does no lasting harm.
        // Phones accept a long-lived authority that their owner installed; only server certificates have a maximum age.
        private val CA_FROM = Date(1_767_225_600_000) // 2026-01-01
        private val CA_UNTIL = Date(2_524_607_999_000) // 2049-12-31

        // iPhones refuse server certificates that last longer than 825 days, and 398 days when the authority is a public one.
        private val LEAF_LIFE_MS = TimeUnit.DAYS.toMillis(397)
        private val LEAF_RENEW_MS = TimeUnit.DAYS.toMillis(30)
        private val CLOCK_SKEW_MS = TimeUnit.DAYS.toMillis(1)

        /** The private IPv4 ranges, which hold every address [Apps.lan] can return. */
        private val HOME_NETWORKS = listOf("10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16")
    }

    private class Authority(val key: PrivateKey, val cert: X509Certificate)

    private class Leaf(val address: String?, val cert: X509Certificate)

    private val random = SecureRandom()
    private var authority: Authority? = null
    private var leaf: Leaf? = null

    /** One key for every server certificate of this process, so a renewal in the middle of a handshake cannot mix two keys. */
    private val leafKeys: KeyPair by lazy { newKeys() }

    /** The authority's certificate for installation on a phone. Contains no private key. */
    fun caCertificate(): X509Certificate = authority().cert

    /** The certificate to show now, followed by the authority that signed it. */
    @Synchronized
    fun serverChain(): Array<X509Certificate> {
        val now = maxOf(Store.clock(), notBefore, CA_FROM.time + CLOCK_SKEW_MS)
        val ip = address()
        val current = leaf?.takeIf {
            it.address == ip && now >= it.cert.notBefore.time && now < it.cert.notAfter.time - LEAF_RENEW_MS
        } ?: Leaf(ip, issueServerCertificate(ip, now)).also {
            leaf = it
            Log.i(TAG, "https certificate for ${Mdns.HOST} and $ip")
        }
        return arrayOf(current.cert, authority().cert)
    }

    /** A server-side TLS context that asks for [serverChain] at every handshake. */
    fun sslContext(): SSLContext = SSLContext.getInstance("TLS").apply {
        init(arrayOf(KeyManager()), null, null)
    }

    private inner class KeyManager : X509ExtendedKeyManager() {
        private fun alias(keyType: String?) = ALIAS.takeIf { keyType == null || keyType.startsWith("EC") }

        override fun chooseServerAlias(keyType: String?, issuers: Array<Principal>?, socket: Socket?) = alias(keyType)
        override fun chooseEngineServerAlias(keyType: String?, issuers: Array<Principal>?, engine: SSLEngine?) = alias(keyType)
        override fun getServerAliases(keyType: String?, issuers: Array<Principal>?) = alias(keyType)?.let { arrayOf(it) }
        override fun getCertificateChain(alias: String?) = serverChain()
        override fun getPrivateKey(alias: String?): PrivateKey = leafKeys.private
        override fun getClientAliases(keyType: String?, issuers: Array<Principal>?): Array<String>? = null
        override fun chooseClientAlias(keyTypes: Array<String>?, issuers: Array<Principal>?, socket: Socket?): String? = null
    }

    // ---- Authority --------------------------------------------------------

    @Synchronized
    private fun authority(): Authority = authority ?: (load() ?: createAuthority()).also { authority = it }

    /** The stored authority, or null when there is none. An unreadable disk throws instead, so a working authority is never replaced by accident. */
    private fun load(): Authority? {
        if (!file.exists()) return null
        val text = file.readText()
        return try {
            val o = JSONObject(text)
            fun bytes(name: String) = Base64.decode(o.getString(name), Base64.NO_WRAP)
            Authority(
                KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(bytes("key"))),
                CertificateFactory.getInstance("X.509").generateCertificate(bytes("cert").inputStream()) as X509Certificate,
            )
        } catch (e: Exception) {
            Log.w(TAG, "stored https authority is damaged, making a new one: ${e.javaClass.simpleName}")
            null
        }
    }

    private fun createAuthority(): Authority {
        val keys = newKeys()
        // The suffix tells two boxes, or an old and a new installation, apart in the phone's settings.
        val suffix = "%04X".format(random.nextInt(0x10000))
        val name = X500Name("CN=Kids TV $suffix")
        val utils = JcaX509ExtensionUtils()
        val cert = JcaX509v3CertificateBuilder(name, serial(), CA_FROM, CA_UNTIL, name, keys.public)
            .addExtension(Extension.basicConstraints, true, BasicConstraints(0))
            .addExtension(Extension.keyUsage, true, KeyUsage(KeyUsage.keyCertSign))
            .addExtension(Extension.subjectKeyIdentifier, false, utils.createSubjectKeyIdentifier(keys.public))
            // A phone trusts this authority for the TV at home and nothing else, even if the key were stolen from the box.
            .addExtension(Extension.nameConstraints, true, NameConstraints(permittedNames(), null))
            .sign(keys.private)
        val text = JSONObject()
            .put("key", Base64.encodeToString(keys.private.encoded, Base64.NO_WRAP))
            .put("cert", Base64.encodeToString(cert.encoded, Base64.NO_WRAP))
            .toString()
        val tmp = File(file.path + ".tmp")
        tmp.writeText(text)
        // Handing out an authority that is gone after a restart would leave phones trusting a dead certificate.
        if (!tmp.renameTo(file)) throw IOException("cannot store the https authority")
        return Authority(keys.private, cert)
    }

    private fun permittedNames(): Array<GeneralSubtree> =
        (listOf(GeneralName(GeneralName.dNSName, Mdns.HOST)) + HOME_NETWORKS.map { GeneralName(GeneralName.iPAddress, it) })
            .map { GeneralSubtree(it) }.toTypedArray()

    // ---- Server certificate -----------------------------------------------

    private fun issueServerCertificate(ip: String?, now: Long): X509Certificate {
        val ca = authority()
        val names = listOfNotNull(
            GeneralName(GeneralName.dNSName, Mdns.HOST),
            ip?.let { GeneralName(GeneralName.iPAddress, it) },
        )
        val from = now - CLOCK_SKEW_MS
        val utils = JcaX509ExtensionUtils()
        return JcaX509v3CertificateBuilder(
            ca.cert, serial(), Date(from), Date(from + LEAF_LIFE_MS), X500Name("CN=${Mdns.HOST}"), leafKeys.public,
        )
            .addExtension(Extension.basicConstraints, true, BasicConstraints(false))
            .addExtension(Extension.keyUsage, true, KeyUsage(KeyUsage.digitalSignature))
            .addExtension(Extension.extendedKeyUsage, false, ExtendedKeyUsage(KeyPurposeId.id_kp_serverAuth))
            .addExtension(Extension.subjectAlternativeName, false, GeneralNames(names.toTypedArray()))
            .addExtension(Extension.authorityKeyIdentifier, false, utils.createAuthorityKeyIdentifier(ca.cert.publicKey))
            .sign(ca.key)
    }

    private fun X509v3CertificateBuilder.sign(key: PrivateKey): X509Certificate {
        val der = build(JcaContentSignerBuilder(SIGNATURE).build(key)).encoded
        return CertificateFactory.getInstance("X.509").generateCertificate(der.inputStream()) as X509Certificate
    }

    private fun serial() = BigInteger(120, random).add(BigInteger.ONE)

    private fun newKeys(): KeyPair =
        KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1"), random) }.generateKeyPair()
}
