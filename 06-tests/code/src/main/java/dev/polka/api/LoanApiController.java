package dev.polka.api;

import java.net.URI;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import dev.polka.api.dto.BorrowRequest;
import dev.polka.api.dto.LoanResponse;
import dev.polka.domain.Loan;
import dev.polka.service.LoanService;
import jakarta.validation.Valid;

/** REST API выдач: взять книгу, вернуть, посмотреть свои и просроченные. */
@RestController
@RequestMapping("/api/loans")
public class LoanApiController {

    // ВРЕМЕННАЯ ЗАГЛУШКА до урока 07: клиент сам сообщает, кто он, в заголовке X-User-Id.
    // Сервер никак не может это проверить — любой может представиться администратором.
    private static final String USER_HEADER = "X-User-Id";

    private final LoanService loanService;
    private final Clock clock;

    public LoanApiController(LoanService loanService, Clock clock) {
        this.loanService = loanService;
        this.clock = clock;
    }

    // POST /api/loans  {"bookId": 5}  →  201 Created
    @PostMapping
    public ResponseEntity<LoanResponse> borrow(@RequestHeader(USER_HEADER) Long userId,
                                               @Valid @RequestBody BorrowRequest request) {
        Loan loan = loanService.borrow(userId, request.bookId());
        return ResponseEntity
                .created(URI.create("/api/loans/" + loan.getId()))
                .body(toResponse(loan));
    }

    // GET /api/loans/my  →  мои книги на руках
    @GetMapping("/my")
    public List<LoanResponse> myLoans(@RequestHeader(USER_HEADER) Long userId) {
        return loanService.activeLoansOf(userId).stream()
                .map(this::toResponse)
                .toList();
    }

    // GET /api/loans/overdue  →  все просроченные выдачи (в уроке 07 закроем: только для ADMIN)
    @GetMapping("/overdue")
    public List<LoanResponse> overdue() {
        return loanService.overdue().stream()
                .map(this::toResponse)
                .toList();
    }

    // GET /api/loans/12
    @GetMapping("/{id}")
    public LoanResponse get(@RequestHeader(USER_HEADER) Long userId, @PathVariable Long id) {
        return toResponse(loanService.get(userId, id));
    }

    // POST /api/loans/12/return  →  вернуть книгу
    @PostMapping("/{id}/return")
    public LoanResponse returnBook(@RequestHeader(USER_HEADER) Long userId, @PathVariable Long id) {
        return toResponse(loanService.returnBook(userId, id));
    }

    private LoanResponse toResponse(Loan loan) {
        return LoanResponse.from(loan, LocalDateTime.now(clock));
    }
}
