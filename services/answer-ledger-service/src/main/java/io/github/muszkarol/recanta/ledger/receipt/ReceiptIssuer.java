package io.github.muszkarol.recanta.ledger.receipt;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.json.JsonMapper;

/** Compact JWS (RFC 7515) with EdDSA (RFC 8037) over {@link ReceiptClaims}. */
public class ReceiptIssuer {

    private static final Base64.Encoder B64URL = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder B64URL_DECODER = Base64.getUrlDecoder();
    private static final byte[] X509_ED25519_PREFIX = HexFormat.of().parseHex("302a300506032b6570032100");

    private final ReceiptSigner signer;
    private final JsonMapper json;

    public ReceiptIssuer(ReceiptSigner signer, JsonMapper json) {
        this.signer = signer;
        this.json = json;
    }

    public String issue(ReceiptClaims claims) {
        Map<String, String> header = new LinkedHashMap<>();
        header.put("alg", "EdDSA");
        header.put("typ", "recanta-receipt+jws");
        header.put("kid", signer.keyId());
        String signingInput = B64URL.encodeToString(json.writeValueAsBytes(header)) + "."
                + B64URL.encodeToString(json.writeValueAsBytes(claims));
        byte[] signature = signer.sign(signingInput.getBytes(StandardCharsets.US_ASCII));
        return signingInput + "." + B64URL.encodeToString(signature);
    }

    /** JWKS document with the public key, for offline verification of receipts. */
    public Map<String, Object> jwks() {
        Map<String, Object> jwk = new LinkedHashMap<>();
        jwk.put("kty", "OKP");
        jwk.put("crv", "Ed25519");
        jwk.put("use", "sig");
        jwk.put("alg", "EdDSA");
        jwk.put("kid", signer.keyId());
        jwk.put("x", B64URL.encodeToString(signer.publicKey()));
        return Map.of("keys", List.of(jwk));
    }

    /** Returns the claims if the signature is valid for the given raw public key. */
    public ReceiptClaims verify(String receipt, byte[] rawPublicKey) {
        String[] parts = receipt.split("\\.", -1);
        if (parts.length != 3) {
            throw new IllegalArgumentException("Not a compact JWS");
        }
        try {
            byte[] x509 = new byte[X509_ED25519_PREFIX.length + rawPublicKey.length];
            System.arraycopy(X509_ED25519_PREFIX, 0, x509, 0, X509_ED25519_PREFIX.length);
            System.arraycopy(rawPublicKey, 0, x509, X509_ED25519_PREFIX.length, rawPublicKey.length);
            PublicKey key = KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(x509));
            Signature verifier = Signature.getInstance("Ed25519");
            verifier.initVerify(key);
            verifier.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
            if (!verifier.verify(B64URL_DECODER.decode(parts[2]))) {
                throw new IllegalArgumentException("Invalid receipt signature");
            }
        } catch (GeneralSecurityException e) {
            throw new IllegalArgumentException("Invalid receipt signature", e);
        }
        return json.readValue(B64URL_DECODER.decode(parts[1]), ReceiptClaims.class);
    }
}
