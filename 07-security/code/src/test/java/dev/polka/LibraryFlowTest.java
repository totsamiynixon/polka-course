package dev.polka;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.function.Consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

import dev.polka.api.dto.LoanResponse;

/**
 * Сквозной (end-to-end) тест: настоящее приложение на случайном порту, настоящая база
 * в Docker, настоящие HTTP-запросы. Проверяем сценарий целиком, как его прошёл бы клиент.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class LibraryFlowTest {

    @LocalServerPort
    int port; // порт, который достался приложению

    RestTestClient client;

    @BeforeEach
    void setUp() {
        client = RestTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
    }

    @Test
    void readerRegistersBorrowsAndReturnsBook() {
        Consumer<HttpHeaders> asNewReader = headers -> headers.setBasicAuth("flow@polka.dev", "secret123");

        // 1. Регистрируемся
        client.post().uri("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {"email": "flow@polka.dev", "name": "Читатель из теста", "password": "secret123"}
                        """)
                .exchange()
                .expectStatus().isCreated();

        // 2. Берём «Преступление и наказание» (id = 9, в библиотеке один экземпляр)
        LoanResponse loan = client.post().uri("/api/loans")
                .headers(asNewReader)
                .contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {"bookId": 9}
                        """)
                .exchange()
                .expectStatus().isCreated()
                .expectBody(LoanResponse.class)
                .returnResult()
                .getResponseBody();
        assertThat(loan).isNotNull();
        assertThat(loan.bookTitle()).isEqualTo("Преступление и наказание");

        // 3. Свободных экземпляров больше нет
        client.get().uri("/api/books/9")
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.available").isEqualTo(0);

        // 4. Книга появилась в «моих»
        client.get().uri("/api/loans/my")
                .headers(asNewReader)
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$[0].id").isEqualTo(loan.id());

        // 5. Возвращаем книгу, а повторный возврат получает 409
        client.post().uri("/api/loans/{id}/return", loan.id())
                .headers(asNewReader)
                .exchange()
                .expectStatus().isOk();

        client.post().uri("/api/loans/{id}/return", loan.id())
                .headers(asNewReader)
                .exchange()
                .expectStatus().isEqualTo(409);
    }

    @Test
    void anonymousCannotBorrow() {
        client.post().uri("/api/loans")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {"bookId": 9}
                        """)
                .exchange()
                .expectStatus().isUnauthorized(); // 401: не представился
    }
}
