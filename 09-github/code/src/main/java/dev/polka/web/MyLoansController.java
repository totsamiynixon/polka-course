package dev.polka.web;

import java.time.Clock;
import java.time.LocalDateTime;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import dev.polka.domain.Loan;
import dev.polka.security.CurrentUser;
import dev.polka.service.BusinessRuleException;
import dev.polka.service.LoanService;

/** Страница «Мои книги»: что у меня на руках и кнопка «Вернуть». */
@Controller
public class MyLoansController {

    private final LoanService loanService;
    private final Clock clock;

    public MyLoansController(LoanService loanService, Clock clock) {
        this.loanService = loanService;
        this.clock = clock;
    }

    @GetMapping("/my")
    public String myLoans(@AuthenticationPrincipal CurrentUser me, Model model) {
        model.addAttribute("loans", loanService.activeLoansOf(me.getId()));
        model.addAttribute("now", LocalDateTime.now(clock)); // чтобы шаблон подсветил просрочки
        return "my-loans";
    }

    @PostMapping("/loans/{id}/return")
    public String returnBook(@PathVariable Long id,
                             @AuthenticationPrincipal CurrentUser me,
                             RedirectAttributes flash) {
        try {
            Loan loan = loanService.returnBook(me.getId(), id);
            flash.addFlashAttribute("success",
                    "Книга «" + loan.getBook().getTitle() + "» возвращена. Спасибо!");
        } catch (BusinessRuleException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/my";
    }
}
