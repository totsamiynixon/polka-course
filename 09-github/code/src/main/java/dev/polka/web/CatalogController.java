package dev.polka.web;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import dev.polka.domain.Loan;
import dev.polka.security.CurrentUser;
import dev.polka.service.BookService;
import dev.polka.service.BusinessRuleException;
import dev.polka.service.LoanService;

/**
 * Страница каталога. @Controller (а не @RestController): методы возвращают
 * ИМЯ ШАБЛОНА, а Thymeleaf превращает шаблон + данные из Model в HTML.
 */
@Controller
public class CatalogController {

    private static final int PAGE_SIZE = 5;

    private final BookService bookService;
    private final LoanService loanService;

    public CatalogController(BookService bookService, LoanService loanService) {
        this.bookService = bookService;
        this.loanService = loanService;
    }

    // GET /?query=код&page=0
    @GetMapping("/")
    public String catalog(@RequestParam(defaultValue = "") String query,
                          @RequestParam(defaultValue = "0") int page,
                          Model model) {
        model.addAttribute("books", bookService.search(query, page, PAGE_SIZE));
        model.addAttribute("query", query);
        return "catalog"; // → src/main/resources/templates/catalog.html
    }

    // Кнопка «Взять». После POST — редирект (паттерн Post/Redirect/Get),
    // чтобы F5 не отправил форму повторно.
    @PostMapping("/books/{id}/borrow")
    public String borrow(@PathVariable Long id,
                         @AuthenticationPrincipal CurrentUser me,
                         RedirectAttributes flash) {
        try {
            Loan loan = loanService.borrow(me.getId(), id);
            // flash-атрибут переживёт редирект и покажется на следующей странице один раз
            flash.addFlashAttribute("success",
                    "Книга «" + loan.getBook().getTitle() + "» теперь у вас на 14 дней");
        } catch (BusinessRuleException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/";
    }
}
