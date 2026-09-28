package dev.polka.api;

import java.net.URI;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import dev.polka.api.dto.BorrowRequest;
import dev.polka.api.dto.LoanResponse;
import dev.polka.domain.Loan;
import dev.polka.security.CurrentUser;
import dev.polka.service.LoanService;
import jakarta.validation.Valid;

/** REST API выдач: взять книгу, вернуть, посмотреть свои и просроченные. */
@RestController
@RequestMapping("/api/loans")
public class LoanApiController {

    private final LoanService loanService;
    private final Clock clock;

    public LoanApiController(LoanService loanService, Clock clock) {
        this.loanService = loanService;
        this.clock = clock;
    }

    // @AuthenticationPrincipal — пользователь, чьи логин и пароль Spring Security уже проверил.
    // Подделать его, как заголовок X-User-Id из урока 05, нельзя.

    // POST /api/loans  {"bookId": 5}  →  201 Created
    @PostMapping
    public ResponseEntity<LoanResponse> borrow(@AuthenticationPrincipal CurrentUser me,
                                               @Valid @RequestBody BorrowRequest request) {
        Loan loan = loanService.borrow(me.getId(), request.bookId());
        return ResponseEntity
                .created(URI.create("/api/loans/" + loan.getId()))
                .body(toResponse(loan));
    }

    // GET /api/loans/my  →  мои книги на руках
    @GetMapping("/my")
    public List<LoanResponse> myLoans(@AuthenticationPrincipal CurrentUser me) {
        return loanService.activeLoansOf(me.getId()).stream()
                .map(this::toResponse)
                .toList();
    }

    // GET /api/loans/overdue  →  все просроченные выдачи (только ADMIN, см. SecurityConfig)
    @GetMapping("/overdue")
    public List<LoanResponse> overdue() {
        return loanService.overdue().stream()
                .map(this::toResponse)
                .toList();
    }

    // GET /api/loans/12
    @GetMapping("/{id}")
    public LoanResponse get(@AuthenticationPrincipal CurrentUser me, @PathVariable Long id) {
        return toResponse(loanService.get(me.getId(), id));
    }

    // POST /api/loans/12/return  →  вернуть книгу
    @PostMapping("/{id}/return")
    public LoanResponse returnBook(@AuthenticationPrincipal CurrentUser me, @PathVariable Long id) {
        return toResponse(loanService.returnBook(me.getId(), id));
    }

    private LoanResponse toResponse(Loan loan) {
        return LoanResponse.from(loan, LocalDateTime.now(clock));
    }
}
