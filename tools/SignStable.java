import com.android.apksig.ApkSigner;
import com.android.apksig.ApkVerifier;
import java.io.*;
import java.util.*;
import java.security.*;
import java.security.cert.X509Certificate;

// Run offline with the owner-held stable PKCS12, outside the project tree.
class SignStable {
    public static void main(String[] args) throws Exception {
        if(args.length!=3) throw new IllegalArgumentException("Expected private.p12 unsigned.apk signed.apk");
        KeyStore store=KeyStore.getInstance("PKCS12");
        try (FileInputStream in=new FileInputStream(args[0])) {store.load(in,new char[0]);}
        PrivateKey key=(PrivateKey)store.getKey("lexicards",new char[0]);
        X509Certificate cert=(X509Certificate)store.getCertificate("lexicards");
        String fingerprint=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(cert.getEncoded()));
        if(!fingerprint.equals("f189afd1ba7319a4238b8c4ed9f32dd37217eb6b736bf0f6b825e6369ffff860"))
            throw new IllegalArgumentException("Unexpected signer");
        File out=new File(args[2]);
        var config=new ApkSigner.SignerConfig.Builder("LEXICARDS",key,List.of(cert)).build();
        new ApkSigner.Builder(List.of(config)).setInputApk(new File(args[1])).setOutputApk(out)
            .setMinSdkVersion(26).setV1SigningEnabled(false).setV2SigningEnabled(true)
            .setV3SigningEnabled(true).setV4SigningEnabled(false).build().sign();
        var result=new ApkVerifier.Builder(out).build().verify();
        if(!result.isVerified() || !result.isVerifiedUsingV2Scheme() || !result.getSignerCertificates().equals(List.of(cert)))
            throw new IllegalStateException("Verification failed "+result.getErrors());
        System.out.println("Verified APK v2 + stable signer "+fingerprint);
    }
}
