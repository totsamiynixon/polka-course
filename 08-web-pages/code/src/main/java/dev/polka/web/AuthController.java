package dev.polka.web;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;

import dev.polka.service.BusinessRuleException;
import dev.polka.service.UserService;
import jakarta.validation.Valid;

/**
 * Страницы входа и регистрации.
 * Сам вход (POST /login) и выход (POST /logout) обрабатывает Spring Security —
 * своих методов для них мы не пишем.
 */
@Controller
public class AuthController {

    private final UserService userService;

    public AuthController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/login")
    public String loginPage() {
        return "login";
    }

    @GetMapping("/register")
    public String registerPage(Model model) {
        model.addAttribute("form", new RegisterForm());
        return "register";
    }

    @PostMapping("/register")
    public String register(@Valid @ModelAttribute("form") RegisterForm form, BindingResult bindingResult) {
        if (bindingResult.hasErrors()) {
            return "register";
        }
        try {
            userService.register(form.getEmail(), form.getName(), form.getPassword());
        } catch (BusinessRuleException e) {
            bindingResult.rejectValue("email", "taken", e.getMessage()); // ошибка у поля email
            return "register";
        }
        return "redirect:/login?registered";
    }
}
