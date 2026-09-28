package dev.polka.playground;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Песочница для урока 04, часть 1: работа с БД на «чистом» JDBC — без Hibernate.
 * Так Java общалась с базами до ORM, и то же самое Hibernate делает «под капотом».
 * Запускается первой (@Order(1)), JpaPlayground — второй.
 */
@Component
@Order(1)
public class JdbcPlayground implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(JdbcPlayground.class);

    // DataSource — «источник соединений» с БД. Spring Boot сам создал его по настройкам
    // из application.yml. Внутри — пул соединений HikariCP: соединения открываются заранее
    // и переиспользуются, потому что открывать новое соединение на каждый запрос долго.
    private final DataSource dataSource;

    public JdbcPlayground(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void run(String... args) throws SQLException {
        log.info("===== JDBC 1. Книги авторов по имени «Мартин…» — PreparedStatement");
        String sql = "SELECT id, title, author FROM books WHERE author LIKE ? ORDER BY title";

        // try-with-resources сам закроет ResultSet и PreparedStatement,
        // а Connection вернёт обратно в пул — даже если вылетит исключение
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, "Мартин%"); // вместо первого ? подставится значение

            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) { // курсор идёт по строкам результата, пока они есть
                    long id = rows.getLong("id");
                    String title = rows.getString("title");
                    String author = rows.getString("author");
                    log.info("  #{} «{}» — {}", id, title, author);
                }
            }
        }

        log.info("===== JDBC 2. SQL-инъекция: почему нельзя склеивать SQL из строк");
        String userInput = "' OR '1'='1"; // такой «email» злоумышленник введёт в форму входа

        String unsafeSql = "SELECT email FROM users WHERE email = '" + userInput + "'";
        log.info("  Склеенный запрос: {}", unsafeSql);
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery(unsafeSql)) {
            log.info("  Склейка строк нашла пользователей: {} — всех до одного!", countRows(rows));
        }

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement =
                     connection.prepareStatement("SELECT email FROM users WHERE email = ?")) {
            statement.setString(1, userInput);
            try (ResultSet rows = statement.executeQuery()) {
                log.info("  PreparedStatement нашёл пользователей: {} — ввод остался просто текстом",
                        countRows(rows));
            }
        }
    }

    private int countRows(ResultSet rows) throws SQLException {
        int count = 0;
        while (rows.next()) {
            count++;
        }
        return count;
    }
}
