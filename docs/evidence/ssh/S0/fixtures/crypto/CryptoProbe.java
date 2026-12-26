import java.security.SecureRandom;
import java.security.Security;
import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;
import javax.crypto.spec.IvParameterSpec;
import org.bouncycastle.crypto.generators.Argon2BytesGenerator;
import org.bouncycastle.crypto.params.Argon2Parameters;
import org.bouncycastle.crypto.modes.ChaCha20Poly1305;
import org.bouncycastle.crypto.params.AEADParameters;
import org.bouncycastle.crypto.params.KeyParameter;
import org.bouncycastle.math.ec.rfc7748.X25519;
import org.bouncycastle.crypto.generators.HKDFBytesGenerator;
import org.bouncycastle.crypto.params.HKDFParameters;

public class CryptoProbe {
    static byte[] argon2(int mKiB, int t, int p, byte[] password, byte[] salt, int outLen) {
        Argon2Parameters params = new Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
            .withVersion(Argon2Parameters.ARGON2_VERSION_13)
            .withIterations(t)
            .withMemoryAsKB(mKiB)
            .withParallelism(p)
            .withSalt(salt)
            .build();
        Argon2BytesGenerator gen = new Argon2BytesGenerator();
        gen.init(params);
        byte[] out = new byte[outLen];
        gen.generateBytes(password, out, 0, outLen);
        return out;
    }

    static String hwm() throws Exception {
        for (String line : java.nio.file.Files.readAllLines(java.nio.file.Path.of("/proc/self/status"))) {
            if (line.startsWith("VmHWM:")) return line.substring(6).trim();
        }
        return "n/a";
    }

    public static void main(String[] args) throws Exception {
        Security.addProvider(new org.bouncycastle.jce.provider.BouncyCastleProvider());
        byte[] password = "correct horse battery staple".getBytes("UTF-8");
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        int iters = 3;
        for (int[] cfg : new int[][]{{65536, 3, 1}, {32768, 3, 1}}) {
            long best = Long.MAX_VALUE, total = 0;
            byte[] key = null;
            for (int i = 0; i < iters; i++) {
                long t0 = System.nanoTime();
                key = argon2(cfg[0], cfg[1], cfg[2], password, salt, 32);
                long ms = (System.nanoTime() - t0) / 1_000_000;
                total += ms; if (ms < best) best = ms;
            }
            System.out.printf("argon2id m=%dKiB t=%d p=%d: runs=%d best=%dms avg=%dms key0=%02x%02x%02x%02x%n",
                cfg[0], cfg[1], cfg[2], iters, best, total / iters, key[0], key[1], key[2], key[3]);
        }

        System.out.println("jvm-vmhwm=" + hwm());

        // BC ChaCha20-Poly1305 IETF (12-byte nonce) round-trip
        byte[] k = new byte[32]; new SecureRandom().nextBytes(k);
        byte[] n = new byte[12]; new SecureRandom().nextBytes(n);
        byte[] ad = "SVS1-header-test".getBytes("UTF-8");
        byte[] pt = "hello starveil".getBytes("UTF-8");
        ChaCha20Poly1305 bc = new ChaCha20Poly1305();
        bc.init(true, new AEADParameters(new KeyParameter(k), 128, n, ad));
        byte[] ct = new byte[bc.getOutputSize(pt.length)];
        int len = bc.processBytes(pt, 0, pt.length, ct, 0);
        len += bc.doFinal(ct, len);
        ChaCha20Poly1305 bc2 = new ChaCha20Poly1305();
        bc2.init(false, new AEADParameters(new KeyParameter(k), 128, n, ad));
        byte[] out = new byte[bc2.getOutputSize(len)];
        int l2 = bc2.processBytes(ct, 0, len, out, 0);
        l2 += bc2.doFinal(out, l2);
        System.out.println("bc-chacha20-poly1305-ietf roundtrip=" + new String(out, 0, l2, "UTF-8"));

        // Platform JCE ChaCha20-Poly1305 with same key/nonce/ad must decrypt BC ciphertext (cross-impl)
        Cipher jce = Cipher.getInstance("ChaCha20-Poly1305");
        jce.init(Cipher.DECRYPT_MODE, new SecretKeySpec(k, "ChaCha20"), new IvParameterSpec(n));
        jce.updateAAD(ad);
        byte[] p2 = jce.doFinal(ct);
        System.out.println("jce-chacha20-poly1305 decrypts-bc=" + new String(p2, "UTF-8"));

        // X25519 key agreement (sealed box primitive)
        byte[] aPriv = new byte[32], bPriv = new byte[32], aPub = new byte[32], bPub = new byte[32];
        byte[] aAgree = new byte[32], bAgree = new byte[32];
        X25519.generatePrivateKey(new SecureRandom(), aPriv);
        X25519.generatePrivateKey(new SecureRandom(), bPriv);
        X25519.generatePublicKey(aPriv, 0, aPub, 0);
        X25519.generatePublicKey(bPriv, 0, bPub, 0);
        X25519.calculateAgreement(aPriv, 0, bPub, 0, aAgree, 0);
        X25519.calculateAgreement(bPriv, 0, aPub, 0, bAgree, 0);
        System.out.println("x25519-agree-equal=" + java.util.Arrays.equals(aAgree, bAgree));

        // HKDF-SHA256
        HKDFBytesGenerator hk = new HKDFBytesGenerator(new org.bouncycastle.crypto.digests.SHA256Digest());
        hk.init(new HKDFParameters(k, salt, "starveil-recovery-wrap".getBytes("UTF-8")));
        byte[] okm = new byte[32];
        hk.generateBytes(okm, 0, 32);
        System.out.printf("hkdf-sha256 okm0=%02x%02x%02x%02x%n", okm[0], okm[1], okm[2], okm[3]);
    }
}
