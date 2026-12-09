package app.kaaj.identity.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Controls public registration. New accounts must verify their email. */
@ConfigurationProperties(prefix = "kaaj.auth")
public record AuthProperties(@DefaultValue("true") boolean simpleSignUp) {
}
