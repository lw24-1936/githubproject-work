package com.openradar.digest;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class DailyDigestWebhookClientTest {
    @Test
    void signsWebhookBodyWithRfc4231HmacSha256Vector() throws Exception {
        byte[] body = "what do ya want for nothing?".getBytes(StandardCharsets.UTF_8);

        assertThat(DailyDigestWebhookClient.sign(body, "Jefe"))
                .isEqualTo("5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843");
    }
}
