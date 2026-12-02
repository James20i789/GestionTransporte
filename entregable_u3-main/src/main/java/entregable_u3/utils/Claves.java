package entregable_u3.utils;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

public final class Claves {
    private static final String PREFIJO = "pbkdf2-sha256";
    private static final int ITERACIONES = 600_000;
    private static final SecureRandom RANDOM = new SecureRandom();

    private Claves() {}

    public static boolean esHash(String valor) {
        return valor != null && valor.startsWith(PREFIJO + "$");
    }

    public static String generarHash(String clave) {
        byte[] sal = new byte[16];
        RANDOM.nextBytes(sal);
        var encoder = Base64.getEncoder();
        return PREFIJO + "$" + encoder.encodeToString(sal) + "$"
                + encoder.encodeToString(derivar(clave, sal));
    }

    public static boolean verificar(String clave, String valor) {
        if (clave == null || !esHash(valor)) {
            return false;
        }
        String[] partes = valor.split("\\$", -1);
        if (partes.length != 3) {
            return false;
        }
        try {
            var decoder = Base64.getDecoder();
            byte[] sal = decoder.decode(partes[1]);
            byte[] hash = decoder.decode(partes[2]);
            return sal.length == 16 && hash.length == 32
                    && MessageDigest.isEqual(hash, derivar(clave, sal));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static byte[] derivar(String clave, byte[] sal) {
        PBEKeySpec spec = new PBEKeySpec(clave.toCharArray(), sal, ITERACIONES, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("PBKDF2 no está disponible", e);
        } finally {
            spec.clearPassword();
        }
    }
}
