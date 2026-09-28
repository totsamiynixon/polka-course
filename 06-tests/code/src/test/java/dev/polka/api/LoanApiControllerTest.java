package dev.polka.api;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import dev.polka.config.ClockConfig;
import dev.polka.domain.Book;
import dev.polka.domain.Loan;
import dev.polka.domain.Role;
import dev.polka.domain.User;
import dev.polka.service.BusinessRuleException;
import dev.polka.service.LoanService;

/**
 * Тест веб-слоя («среза»). @WebMvcTest поднимает только MVC: контроллер, обработчик
 * ошибок и JSON. Сервисов, репозиториев и базы нет — вместо LoanService подставлен мок.
 * Проверяем именно HTTP: адреса, заголовки, коды ответов, JSON.
 */
@WebMvcTest(LoanApiController.class)
@Import(ClockConfig.class) // контроллеру нужны часы, а @Configuration-классы срез сам не подключает
class LoanApiControllerTest {

    @Autowired
    MockMvc mvc; // «браузер понарошку»: отправляет запросы в приложение без настоящего сервера

    @MockitoBean
    LoanService loanService; // в контексте Spring вместо настоящего сервиса будет мок

    @Test
    void borrowReturns201AndLocation() throws Exception {
        when(loanService.borrow(2L, 6L)).thenReturn(loan(100L, 2L, "Анна", 6L, "Рефакторинг"));

        mvc.perform(post("/api/loans")
                        .header("X-User-Id", 2)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"bookId": 6}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/loans/100"))
                .andExpect(jsonPath("$.bookTitle").value("Рефакторинг"))
                .andExpect(jsonPath("$.userName").value("Анна"))
                .andExpect(jsonPath("$.overdue").value(false));
    }

    @Test
    void borrowWhenRuleIsBrokenReturns409ProblemDetail() throws Exception {
        when(loanService.borrow(2L, 6L))
                .thenThrow(new BusinessRuleException("На руках уже 3 книги — сначала верните одну"));

        mvc.perform(post("/api/loans")
                        .header("X-User-Id", 2)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"bookId": 6}
                                """))
                .andExpect(status().isConflict())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.detail").value("На руках уже 3 книги — сначала верните одну"));
    }

    @Test
    void borrowWithoutBookIdReturns400() throws Exception {
        mvc.perform(post("/api/loans")
                        .header("X-User-Id", 2)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.bookId").value("Укажите id книги"));

        verifyNoInteractions(loanService); // до сервиса запрос даже не дошёл
    }

    @Test
    void borrowWithoutUserHeaderReturns400() throws Exception {
        mvc.perform(post("/api/loans")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"bookId": 6}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Required header 'X-User-Id' is not present."));
    }

    @Test
    void myLoansReturnsJsonArray() throws Exception {
        when(loanService.activeLoansOf(2L)).thenReturn(List.of(loan(100L, 2L, "Анна", 6L, "Рефакторинг")));

        mvc.perform(get("/api/loans/my").header("X-User-Id", 2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].bookTitle").value("Рефакторинг"));
    }

    // ---------- вспомогательный метод ----------

    static Loan loan(Long loanId, Long userId, String userName, Long bookId, String title) {
        User user = new User(userName + "@polka.dev", userName, "hash", Role.USER);
        ReflectionTestUtils.setField(user, "id", userId); // id обычно выдаёт база, тут ставим сами
        Book book = new Book(title, "Автор", 2018, 1);
        ReflectionTestUtils.setField(book, "id", bookId);
        LocalDateTime now = LocalDateTime.now();
        Loan loan = new Loan(user, book, now, now.plusDays(14));
        ReflectionTestUtils.setField(loan, "id", loanId);
        return loan;
    }
}
