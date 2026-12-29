package com.claimflow.common.crypto;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * 개인정보를 AES-256-GCM으로 암호화한다. GCM은 내용을 숨길 뿐 아니라, 저장된 값이 바뀌었으면 복호화를 거부한다.
 * 결과는 Base64(IV + 암호문 + 인증 태그)이다.
 */
public class PersonalDataCipher {

    private static final String ALGORITHM = "AES/GCM/NoPadding";
    private static final int KEY_BYTES = 32;
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SecretKey key;
    private final SecureRandom random = new SecureRandom();

    public PersonalDataCipher(String base64Key) {
        this.key = new SecretKeySpec(decodeKey(base64Key), "AES");
    }

    public String encrypt(String plainText) {
        // IV는 매번 새로 만든다. 같은 주민번호도 다른 값으로 저장되고, GCM은 같은 키에 IV를 다시 쓰면 안전하지 않다.
        byte[] iv = new byte[IV_BYTES];
        random.nextBytes(iv);
        try {
            byte[] encrypted = cipher(Cipher.ENCRYPT_MODE, iv).doFinal(plainText.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(
                    ByteBuffer.allocate(iv.length + encrypted.length).put(iv).put(encrypted).array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("개인정보를 암호화하지 못했습니다.", e);
        }
    }

    public String decrypt(String cipherText) {
        try {
            ByteBuffer buffer = ByteBuffer.wrap(Base64.getDecoder().decode(cipherText));
            byte[] iv = new byte[IV_BYTES];
            buffer.get(iv);
            byte[] encrypted = new byte[buffer.remaining()];
            buffer.get(encrypted);
            return new String(cipher(Cipher.DECRYPT_MODE, iv).doFinal(encrypted), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | RuntimeException e) {
            throw new IllegalStateException("개인정보를 복호화하지 못했습니다. 암호화 키가 바뀌었거나 저장된 값이 손상됐습니다.", e);
        }
    }

    private Cipher cipher(int mode, byte[] iv) throws GeneralSecurityException {
        // Cipher는 여러 스레드가 함께 쓸 수 없어 매번 만든다.
        Cipher cipher = Cipher.getInstance(ALGORITHM);
        cipher.init(mode, key, new GCMParameterSpec(TAG_BITS, iv));
        return cipher;
    }

    /** 잘못된 키로 시작하면 나중에 데이터를 읽지 못하므로 바로 멈춘다. 오류 메시지에 키 값은 넣지 않는다. */
    private static byte[] decodeKey(String base64Key) {
        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(base64Key.trim());
        } catch (IllegalArgumentException e) {
            decoded = new byte[0];
        }
        if (decoded.length != KEY_BYTES) {
            throw new IllegalArgumentException(
                    "PII_ENCRYPTION_KEY가 없거나 잘못됐습니다. 32바이트를 Base64로 적어야 합니다(openssl rand -base64 32).");
        }
        return decoded;
    }
}
