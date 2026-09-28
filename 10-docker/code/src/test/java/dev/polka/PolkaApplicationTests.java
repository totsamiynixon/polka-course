package dev.polka;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/** Самый простой интеграционный тест: приложение вообще поднимается. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class PolkaApplicationTests {

    @Test
    void contextLoads() {
        // Тело пустое, и это нормально. Тест упадёт, если не создастся какой-нибудь бин,
        // не применятся миграции или сущности не совпадут со схемой БД.
    }
}
