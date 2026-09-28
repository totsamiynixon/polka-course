package dev.polka.api;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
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
import dev.polka.config.SecurityConfig;
import dev.polka.domain.Book;
import dev.polka.domain.Loan;
import dev.polka.domain.Role;
import dev.polka.domain.User;
import dev.polka.security.CurrentUser;
import dev.polka.service.BusinessRuleException;
import dev.polka.service.LoanService;

/**
 * Тест веб-слоя («среза»). @WebMvcTest поднимает только MVC: контроллер, обработчики
 * ошибок, JSON и Spring Security. Сервисов, репозиториев и базы нет — вместо LoanService
 * подставлен мок. Проверяем именно HTTP: адреса, коды ответов, JSON, права доступа.
 */
@WebMvcTest(LoanApiController.class)
@Import({SecurityConfig.class, ClockConfig.class}) // наши настройки безопасности и часы
class LoanApiControllerTest {

    @Autowired
    MockMvc mvc; // «браузер понарошку»: отправляет запросы в приложение без настоящего сервера

    @MockitoBean
    LoanService loanService; // в контексте Spring вместо настоящего сервиса будет мок

    final CurrentUser anna = currentUser(2L, "Анна", Role.USER);
    final CurrentUser admin = currentUser(1L, "Администратор", Role.ADMIN);

    @Test
    void borrowReturns201AndLocation() throws Exception {
        when(loanService.borrow(2L, 6L)).thenReturn(loan(100L, 2L, "Анна", 6L, "Рефакторинг"));

        mvc.perform(post("/api/loans")
                        .with(user(anna)) // запрос от имени вошедшей Анны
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
                        .with(user(anna))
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
    void borrowWithoutLoginReturns401() throws Exception {
        mvc.perform(post("/api/loans")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"bookId": 6}
                                """))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(loanService); // до сервиса запрос даже не дошёл
    }

    @Test
    void borrowWithoutBookIdReturns400() throws Exception {
        mvc.perform(post("/api/loans")
                        .with(user(anna))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.bookId").value("Укажите id книги"));
    }

    @Test
    void overdueForReaderReturns403() throws Exception {
        mvc.perform(get("/api/loans/overdue").with(user(anna)))
                .andExpect(status().isForbidden());
    }

    @Test
    void overdueForAdminReturns200() throws Exception {
        when(loanService.overdue()).thenReturn(List.of());

        mvc.perform(get("/api/loans/overdue").with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    // ---------- вспомогательные методы ----------

    static CurrentUser currentUser(Long id, String name, Role role) {
        User user = new User(name + "@polka.dev", name, "hash", role);
        ReflectionTestUtils.setField(user, "id", id);
        return new CurrentUser(user);
    }

    static Loan loan(Long loanId, Long userId, String userName, Long bookId, String title) {
        User user = new User(userName + "@polka.dev", userName, "hash", Role.USER);
        ReflectionTestUtils.setField(user, "id", userId);
        Book book = new Book(title, "Автор", 2018, 1);
        ReflectionTestUtils.setField(book, "id", bookId);
        LocalDateTime now = LocalDateTime.now();
        Loan loan = new Loan(user, book, now, now.plusDays(14));
        ReflectionTestUtils.setField(loan, "id", loanId);
        return loan;
    }
}
