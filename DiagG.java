import java.security.*;
import java.security.interfaces.RSAPrivateCrtKey;
import java.math.BigInteger;
import java.security.MessageDigest;

public class DiagG {
    public static void main(String[] a) throws Exception {
        KeyPairGenerator g = KeyPairGenerator.getInstance("RSA"); g.initialize(2048);
        RSAPrivateCrtKey k = (RSAPrivateCrtKey) g.generateKeyPair().getPrivate();
        byte[] token = new byte[20];
        for (int i = 0; i < 20; i++) token[i] = (byte)(i+1);
        // Sign the SHA-1 hash of token using "SHA1withRSA", then confirm: does SHA1withRSA hash the input first?
        // If we feed raw hash, signature would double-hash.
        byte[] hash = MessageDigest.getInstance("SHA-1").digest(token);
        Signature sg = Signature.getInstance("SHA1withRSA");
        sg.initSign(k); sg.update(hash);
        byte[] sig = sg.sign();
        Signature v = Signature.getInstance("SHA1withRSA");
        v.initVerify(k.getPublic() == null ? pair : null);
    }
}
