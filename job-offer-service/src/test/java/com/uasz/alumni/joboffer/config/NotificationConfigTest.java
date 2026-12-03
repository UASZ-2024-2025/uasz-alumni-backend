package com.uasz.alumni.joboffer.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.io.ClassPathResource;

/** Les placeholders de @Retryable (UnreadCountsClient, ALUM-243) doivent exister dans le vrai application.yaml. */
class NotificationConfigTest {

    @Test
    void lesCleDuRetryDesNonLusSontSousNotification() {
        YamlPropertiesFactoryBean yaml = new YamlPropertiesFactoryBean();
        yaml.setResources(new ClassPathResource("application.yaml"));
        Properties props = yaml.getObject();

        assertThat(props).containsKeys(
            "notification.unread.retry.max-retries",
            "notification.unread.retry.delay-ms",
            "notification.unread.retry.multiplier",
            "notification.unread.retry.max-delay-ms");
    }
}
