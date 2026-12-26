package com.weshape.backend.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** The pool settings in application.yml must reach the hand-built pool, or Neon never sleeps for long. */
class DataSourceConfigTest {

    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(DataSourceConfig.class);

    @Test
    void idleConnectionsAreLetGoWithAProviderStyleUrl() {
        check("postgresql://user:secret@localhost:5432/weshape");
    }

    @Test
    void idleConnectionsAreLetGoWithAJdbcUrl() {
        check("jdbc:postgresql://localhost:5432/weshape");
    }

    private void check(String url) {
        context.withPropertyValues("spring.profiles.active=test", "spring.datasource.url=" + url)
                .run(c -> {
                    HikariDataSource pool = c.getBean(HikariDataSource.class);
                    assertThat(pool.getMinimumIdle()).isZero();
                    assertThat(pool.getIdleTimeout()).isEqualTo(60_000);
                    assertThat(pool.getConnectionTimeout()).isEqualTo(30_000);
                    assertThat(pool.getMaximumPoolSize()).isEqualTo(5);
                });
    }
}
