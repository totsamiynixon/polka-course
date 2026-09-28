package dev.polka.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.JdbcTest;
import org.springframework.context.annotation.Import;

import dev.polka.TestcontainersConfiguration;

/**
 * @JdbcTest — «срез» для кода на чистом JDBC: DataSource, JdbcClient и Flyway, без JPA.
 * ReportRepository — не JPA-репозиторий, поэтому подключаем его явно через @Import.
 */
@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({ReportRepository.class, TestcontainersConfiguration.class})
class ReportRepositoryTest {

    @Autowired
    ReportRepository reports;

    @Test
    void popularBooksAreSortedByTimesBorrowed() {
        // Проверяем на тестовых данных из миграции V2: «Чистый код» брали дважды, остальные — не больше раза
        List<PopularBook> top = reports.findPopularBooks(2);

        assertThat(top).hasSize(2);
        assertThat(top.getFirst().title()).isEqualTo("Чистый код");
        assertThat(top.getFirst().timesBorrowed()).isEqualTo(2);
        assertThat(top.get(1).timesBorrowed()).isEqualTo(1);
    }
}
