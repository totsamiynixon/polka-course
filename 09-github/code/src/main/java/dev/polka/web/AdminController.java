package dev.polka.web;

import java.time.Clock;
import java.time.LocalDateTime;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import dev.polka.domain.Book;
import dev.polka.domain.Loan;
import dev.polka.security.CurrentUser;
import dev.polka.service.BookService;
import dev.polka.service.BusinessRuleException;
import dev.polka.service.LoanService;
import jakarta.validation.Valid;

/**
 * Страницы администратора: добавить, изменить, удалить книгу; просрочки.
 * Все адреса /admin/** доступны только роли ADMIN — это правило в SecurityConfig.
 */
@Controller
@RequestMapping("/admin")
public class AdminController {

    private final BookService bookService;
    private final LoanService loanService;
    private final Clock clock;

    public AdminController(BookService bookService, LoanService loanService, Clock clock) {
        this.bookService = bookService;
        this.loanService = loanService;
        this.clock = clock;
    }

    // Пустая форма новой книги
    @GetMapping("/books/new")
    public String newBookForm(Model model) {
        model.addAttribute("form", new BookForm());
        return "admin/book-form";
    }

    // Отправка формы новой книги.
    // @Valid проверит поля, а результат проверки попадёт в BindingResult (он должен идти сразу после формы).
    @PostMapping("/books")
    public String createBook(@Valid @ModelAttribute("form") BookForm form,
                             BindingResult bindingResult,
                             RedirectAttributes flash) {
        if (bindingResult.hasErrors()) {
            return "admin/book-form"; // показываем ту же форму, уже с ошибками и введёнными данными
        }
        Book book = bookService.create(
                form.getTitle(), form.getAuthor(), form.getPublishedYear(), form.getTotalCopies());
        flash.addFlashAttribute("success", "Книга «" + book.getTitle() + "» добавлена");
        return "redirect:/";
    }

    // Форма редактирования, заполненная текущими данными книги
    @GetMapping("/books/{id}/edit")
    public String editBookForm(@PathVariable Long id, Model model) {
        model.addAttribute("form", BookForm.from(bookService.get(id)));
        model.addAttribute("bookId", id);
        return "admin/book-form";
    }

    @PostMapping("/books/{id}")
    public String updateBook(@PathVariable Long id,
                             @Valid @ModelAttribute("form") BookForm form,
                             BindingResult bindingResult,
                             Model model,
                             RedirectAttributes flash) {
        model.addAttribute("bookId", id);
        if (bindingResult.hasErrors()) {
            return "admin/book-form";
        }
        try {
            bookService.update(id, form.getTitle(), form.getAuthor(),
                    form.getPublishedYear(), form.getTotalCopies());
        } catch (BusinessRuleException e) {
            // ошибка всей формы, а не конкретного поля
            bindingResult.reject("businessRule", e.getMessage());
            return "admin/book-form";
        }
        flash.addFlashAttribute("success", "Изменения сохранены");
        return "redirect:/";
    }

    @PostMapping("/books/{id}/delete")
    public String deleteBook(@PathVariable Long id, RedirectAttributes flash) {
        try {
            bookService.delete(id);
            flash.addFlashAttribute("success", "Книга удалена");
            return "redirect:/";
        } catch (BusinessRuleException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/admin/books/" + id + "/edit";
        }
    }

    @GetMapping("/overdue")
    public String overdue(Model model) {
        model.addAttribute("loans", loanService.overdue());
        model.addAttribute("now", LocalDateTime.now(clock));
        return "admin/overdue";
    }

    // Администратор отмечает, что читатель вернул книгу
    @PostMapping("/loans/{id}/return")
    public String returnForReader(@PathVariable Long id,
                                  @AuthenticationPrincipal CurrentUser me,
                                  RedirectAttributes flash) {
        try {
            Loan loan = loanService.returnBook(me.getId(), id);
            flash.addFlashAttribute("success", "Отмечено: «" + loan.getBook().getTitle()
                    + "» вернул(а) " + loan.getUser().getName());
        } catch (BusinessRuleException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/overdue";
    }
}
