package org.skywatch.skywatchapi.users;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

@Service
public class UserService {

    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public User resolveUser(String apiKey) {
        String hash = sha256Hex(apiKey);
        return userRepository.findByApiKeyHash(hash)
                .orElseGet(() -> createOrLoadUser(hash));
    }

    private User createOrLoadUser(String hash) {
        try {
            return userRepository.saveAndFlush(User.create(hash));
        } catch (DataIntegrityViolationException ex) {
            return userRepository.findByApiKeyHash(hash)
                    .orElseThrow(() -> ex);
        }
    }

    private static String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(64);
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
