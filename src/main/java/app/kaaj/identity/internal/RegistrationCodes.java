package app.kaaj.identity.internal;

import app.kaaj.shared.KaajException;
import app.kaaj.shared.UuidV7;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
class RegistrationCodes {
    private static final String PURPOSE = "VERIFY_EMAIL";
    private static final int MAX_ATTEMPTS = 5;
    private final SecureRandom random = new SecureRandom();
    private final EmailCodeRepository codes;
    private final JdbcClient jdbc;
    private final JavaMailSender mail;
    private final VerificationEmail verificationEmail;
    private final Clock clock;
    private final String from;
    private final String secret;

    RegistrationCodes(EmailCodeRepository codes, JdbcClient jdbc, JavaMailSender mail,
                      VerificationEmail verificationEmail, Clock clock,
                      @Value("${spring.mail.username:}") String from,
                      @Value("${kaaj.auth.code-secret:}") String secret) {
        this.codes = codes;
        this.jdbc = jdbc;
        this.mail = mail;
        this.verificationEmail = verificationEmail;
        this.clock = clock;
        this.from = from;
        this.secret = secret;
    }

    // There is no account row to lock before sign-up. Serialize sends and confirmations for this address.
    void lockAddress(String email) {
        jdbc.sql("select pg_advisory_xact_lock(hashtextextended(?, 0))")
                .param(email).query((rs, row) -> true).single();
    }

    void send(String email) {
        if (from.isBlank()) throw unavailable();
        Instant now = clock.instant();
        var last = codes.findFirstByEmailAndPurposeOrderByCreatedAtDesc(email, PURPOSE);
        if (last.isPresent() && last.get().createdAt().plusSeconds(60).isAfter(now)) {
            throw KaajException.tooManyRequests("auth.code.wait");
        }
        if (codes.countByEmailAndCreatedAtAfter(email, now.minus(Duration.ofHours(1))) >= 5) {
            throw KaajException.tooManyRequests("auth.code.limit");
        }
        String code = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
        codes.saveAndFlush(new EmailCode(UuidV7.next(), email, PURPOSE, hash(email, code),
                now.plus(Duration.ofMinutes(10)), now));

        try {
            verificationEmail.send(mail, from, email, code);
        } catch (MailException failure) {
            // The request transaction rolls back, so a failed delivery doesn't invalidate the previous code.
            throw unavailable();
        }
    }

    void consume(String email, String code) {
        Instant now = clock.instant();
        EmailCode current = codes.findFirstByEmailAndPurposeOrderByCreatedAtDesc(email, PURPOSE)
                .orElseThrow(() -> KaajException.badRequest("auth.code.invalid"));
        if (current.usedAt() != null || !current.expiresAt().isAfter(now)) {
            throw KaajException.badRequest("auth.code.invalid");
        }
        if (current.attempts() >= MAX_ATTEMPTS) throw KaajException.tooManyRequests("auth.code.locked");
        String candidate = hash(email, code);
        current.addAttempt();
        if (!MessageDigest.isEqual(HexFormat.of().parseHex(current.codeHash()), HexFormat.of().parseHex(candidate))) {
            throw KaajException.badRequest("auth.code.invalid");
        }
        current.markUsed(now);
    }

    private String hash(String email, String code) {
        if (secret.isBlank() || secret.length() < 32) throw unavailable();
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal((email + "|" + PURPOSE + "|" + code).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Cannot authenticate email verification codes", ex);
        }
    }

    private static KaajException unavailable() {
        return new KaajException(HttpStatus.SERVICE_UNAVAILABLE, "auth.code.unavailable");
    }
}
