package com.eeasyshopping.authservice.security;

import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class JwtKeyProvider {

    private static final Logger LOG = LoggerFactory.getLogger(JwtKeyProvider.class);

    private final PrivateKey privateKey;
    private final PublicKey publicKey;

    public JwtKeyProvider(
            @Value("${app.jwt.private-key-base64:}") String privateKeyBase64,
            @Value("${app.jwt.public-key-base64:}") String publicKeyBase64
    ) {
        boolean hasPrivate = privateKeyBase64 != null && !privateKeyBase64.isBlank();
        boolean hasPublic = publicKeyBase64 != null && !publicKeyBase64.isBlank();

        if (!hasPrivate && !hasPublic) {
            KeyPair ephemeral = generateEphemeralKeyPair();
            this.privateKey = ephemeral.getPrivate();
            this.publicKey = ephemeral.getPublic();
            LOG.warn("JWT_PRIVATE_KEY_BASE64 and JWT_PUBLIC_KEY_BASE64 are blank; using ephemeral 2048-bit RSA keypair.");
            return;
        }
        if (!hasPrivate) {
            throw new IllegalStateException("JWT private key configuration is missing while public key is set.");
        }

        this.privateKey = parsePrivateKey(privateKeyBase64);
        if (hasPublic) {
            this.publicKey = parsePublicKey(publicKeyBase64);
        } else {
            this.publicKey = derivePublicKey(this.privateKey);
        }
    }

    public PrivateKey getPrivateKey() {
        return privateKey;
    }

    public PublicKey getPublicKey() {
        return publicKey;
    }

    private KeyPair generateEphemeralKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to generate ephemeral RSA keypair", ex);
        }
    }

    private PrivateKey parsePrivateKey(String base64) {
        try {
            byte[] decoded = Base64.getDecoder().decode(base64.trim());
            PKCS8EncodedKeySpec spec = new PKCS8EncodedKeySpec(decoded);
            return KeyFactory.getInstance("RSA").generatePrivate(spec);
        } catch (Exception ex) {
            throw new IllegalStateException("Invalid JWT RSA private key configuration", ex);
        }
    }

    private PublicKey parsePublicKey(String base64) {
        try {
            byte[] decoded = Base64.getDecoder().decode(base64.trim());
            X509EncodedKeySpec spec = new X509EncodedKeySpec(decoded);
            return KeyFactory.getInstance("RSA").generatePublic(spec);
        } catch (Exception ex) {
            throw new IllegalStateException("Invalid JWT RSA public key configuration", ex);
        }
    }

    private PublicKey derivePublicKey(PrivateKey key) {
        if (key instanceof RSAPrivateCrtKey crtKey) {
            try {
                RSAPublicKeySpec spec = new RSAPublicKeySpec(crtKey.getModulus(), crtKey.getPublicExponent());
                return KeyFactory.getInstance("RSA").generatePublic(spec);
            } catch (Exception ex) {
                throw new IllegalStateException("Failed to derive RSA public key from private key", ex);
            }
        }
        throw new IllegalStateException("JWT public key is missing and cannot be derived from private key");
    }
}
