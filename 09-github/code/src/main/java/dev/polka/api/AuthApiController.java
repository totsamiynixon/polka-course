package dev.polka.api;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import dev.polka.api.dto.RegisterRequest;
import dev.polka.api.dto.UserResponse;
import dev.polka.security.CurrentUser;
import dev.polka.service.UserService;
import jakarta.validation.Valid;

/** Регистрация и «кто я». */
@RestController
@RequestMapping("/api/auth")
public class AuthApiController {

    private final UserService userService;

    public AuthApiController(UserService userService) {
        this.userService = userService;
    }

    // POST /api/auth/register — доступен без входа (см. SecurityConfig)
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse register(@Valid @RequestBody RegisterRequest request) {
        return UserResponse.from(userService.register(request.email(), request.name(), request.password()));
    }

    // GET /api/auth/me — удобно проверить, что логин и пароль приняты
    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal CurrentUser me) {
        return new UserResponse(me.getId(), me.getUsername(), me.getName(), me.getRole());
    }
}
