package com.kidstv.launcher

import org.bouncycastle.asn1.ASN1OctetString
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.asn1.x509.GeneralName
import org.bouncycastle.asn1.x509.GeneralNames
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.math.BigInteger
import java.security.KeyFactory
import java.security.cert.CertPathValidator
import java.security.cert.CertPathValidatorException
import java.security.cert.CertificateFactory
import java.security.cert.PKIXParameters
import java.security.cert.TrustAnchor
import java.security.cert.X509Certificate
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Base64
import java.util.Date
import java.util.concurrent.TimeUnit

class TlsIdentityTest : TvTest() {
    private lateinit var file: File
    private var ip: String? = "192.168.1.18"
    private var now = 1_800_000_000_000 // January 2027

    @Before
    fun prepareIdentity() {
        file = File(app.filesDir, "ca-test.json").apply { delete() }
        Store.clock = { now }
    }

    private fun identity() = TlsIdentity(file, notBefore = 0) { ip }

    private fun X509Certificate.names() = subjectAlternativeNames.map { it[1] as String }

    /** Checks [leaf] the way a phone does that trusts only [ca], including the limits written into [ca]. */
    private fun validate(leaf: X509Certificate, ca: X509Certificate) {
        val limits = ASN1OctetString.getInstance(ca.getExtensionValue(Extension.nameConstraints.id)).octets
        val params = PKIXParameters(setOf(TrustAnchor(ca, limits))).apply {
            isRevocationEnabled = false
            date = Date(now)
        }
        // Java's own validator refuses an anchor with limits.
        CertPathValidator.getInstance("PKIX", BouncyCastleProvider()).validate(CertificateFactory.getInstance("X.509").generateCertPath(listOf(leaf)), params)
    }

    @Test
    fun `the authority survives a restart of the app`() {
        val first = identity().caCertificate()
        assertArrayEquals(first.encoded, identity().caCertificate().encoded)
        validate(identity().serverChain()[0], first)
    }

    @Test
    fun `the server certificate meets the rules of iPhones and Android`() {
        val leaf = identity().serverChain()[0]
        assertEquals(listOf(Mdns.HOST, ip), leaf.names())
        assertEquals(listOf("1.3.6.1.5.5.7.3.1"), leaf.extendedKeyUsage)
        assertTrue(leaf.notAfter.time - leaf.notBefore.time <= TimeUnit.DAYS.toMillis(398))
        assertEquals(-1, leaf.basicConstraints)
        assertEquals("SHA256withECDSA", leaf.sigAlgName)
    }

    @Test
    fun `the certificate is kept until the address changes`() {
        val tv = identity()
        val before = tv.serverChain()
        assertSame(before[0], tv.serverChain()[0])

        ip = "10.0.0.7"
        val after = tv.serverChain()
        assertEquals(listOf(Mdns.HOST, "10.0.0.7"), after[0].names())
        assertEquals(before[1], after[1])
        validate(after[0], before[1])

        ip = null
        assertEquals(listOf(Mdns.HOST), tv.serverChain()[0].names())
    }

    @Test
    fun `the certificate is renewed before it runs out`() {
        val tv = identity()
        val first = tv.serverChain()
        now += TimeUnit.DAYS.toMillis(370)
        val second = tv.serverChain()
        assertNotEquals(first[0].serialNumber, second[0].serialNumber)
        assertEquals(first[1], second[1])
        validate(second[0], first[1])
    }

    @Test
    fun `a box whose clock is behind still shows a certificate that phones accept`() {
        val real = now
        val installed = real - TimeUnit.DAYS.toMillis(300)
        now = 0
        val chain = TlsIdentity(file, notBefore = installed) { ip }.serverChain()
        now = real
        validate(chain[0], chain[1])
    }

    @Test
    fun `the authority cannot vouch for any other site`() {
        val ca = identity().caCertificate()
        val key = KeyFactory.getInstance("EC").generatePrivate(
            PKCS8EncodedKeySpec(Base64.getDecoder().decode(JSONObject(file.readText()).getString("key"))),
        )
        fun forged(type: Int, name: String): X509Certificate {
            val der = JcaX509v3CertificateBuilder(
                ca, BigInteger.TEN, Date(now - 1000), Date(now + 100_000), X500Name("CN=forged"), ca.publicKey,
            )
                .addExtension(Extension.subjectAlternativeName, false, GeneralNames(GeneralName(type, name)))
                .build(JcaContentSignerBuilder("SHA256withECDSA").build(key)).encoded
            return CertificateFactory.getInstance("X.509").generateCertificate(der.inputStream()) as X509Certificate
        }
        validate(forged(GeneralName.dNSName, Mdns.HOST), ca)
        validate(forged(GeneralName.iPAddress, "192.168.100.5"), ca)
        for ((type, name) in listOf(GeneralName.dNSName to "bank.example", GeneralName.iPAddress to "8.8.8.8")) {
            assertThrows(CertPathValidatorException::class.java) { validate(forged(type, name), ca) }
        }
    }

    @Test
    fun `a damaged file is replaced by a new authority`() {
        val old = identity().caCertificate()
        file.writeText("{\"key\":")
        val fresh = identity().caCertificate()
        assertNotEquals(old, fresh)
        assertEquals(fresh, identity().caCertificate())
    }
}
