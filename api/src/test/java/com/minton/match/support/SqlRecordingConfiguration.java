package com.minton.match.support;

import org.hibernate.cfg.AvailableSettings;
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/** {@link SqlRecorder}를 Hibernate에 붙인다. */
@TestConfiguration(proxyBeanMethods = false)
public class SqlRecordingConfiguration {

    @Bean
    HibernatePropertiesCustomizer sqlRecorderCustomizer() {
        return properties -> properties.put(AvailableSettings.STATEMENT_INSPECTOR, new SqlRecorder());
    }
}
