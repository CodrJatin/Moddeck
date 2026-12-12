package dev.toolkit.core.adb

import org.bouncycastle.asn1.ASN1EncodableVector
import org.bouncycastle.asn1.ASN1Encoding
import org.bouncycastle.asn1.ASN1Integer
import org.bouncycastle.asn1.DERBitString
import org.bouncycastle.asn1.DERNull
import org.bouncycastle.asn1.DERSequence
import org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.AlgorithmIdentifier
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo
import org.bouncycastle.asn1.x509.Time
import org.bouncycastle.asn1.x509.V3TBSCertificateGenerator
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.Date
import java.util.concurrent.TimeUnit

/**
 * The key ADB knows Moddeck by while it grants itself the permission. It lives only in memory
 * for one setup attempt and is never written to disk, so there is nothing to delete afterwards.
 */
class AdbKeys(val privateKey: PrivateKey, val certificate: X509Certificate) {
    companion object {
        /** A fresh RSA key and a self-signed certificate for it, as ADB's TLS expects. */
        fun generate(name: String = "Moddeck", now: Date = Date()): AdbKeys {
            val keyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
            val subject = X500Name("CN=$name")
            val algorithm = AlgorithmIdentifier(PKCSObjectIdentifiers.sha256WithRSAEncryption, DERNull.INSTANCE)
            val tbs = V3TBSCertificateGenerator().apply {
                setSerialNumber(ASN1Integer(BigInteger(63, SecureRandom()).add(BigInteger.ONE)))
                setIssuer(subject)
                setSubject(subject)
                setStartDate(Time(Date(now.time - TimeUnit.MINUTES.toMillis(5))))
                setEndDate(Time(Date(now.time + TimeUnit.DAYS.toMillis(1))))
                setSubjectPublicKeyInfo(SubjectPublicKeyInfo.getInstance(keyPair.public.encoded))
                setSignature(algorithm)
            }.generateTBSCertificate()
            val signature = Signature.getInstance("SHA256withRSA").run {
                initSign(keyPair.private)
                update(tbs.getEncoded(ASN1Encoding.DER))
                sign()
            }
            val der = DERSequence(
                ASN1EncodableVector().apply {
                    add(tbs)
                    add(algorithm)
                    add(DERBitString(signature))
                },
            ).getEncoded(ASN1Encoding.DER)
            val certificate = CertificateFactory.getInstance("X.509")
                .generateCertificate(der.inputStream()) as X509Certificate
            return AdbKeys(keyPair.private, certificate)
        }
    }
}
