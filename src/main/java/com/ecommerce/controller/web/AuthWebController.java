package com.ecommerce.controller.web;

import com.ecommerce.dto.RegisterRequest;
import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.ConflictException;
import com.ecommerce.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Handles customer/admin web login page rendering and customer registration.
 */
@Controller
public class AuthWebController {

    private final AuthService authService;

    public AuthWebController(AuthService authService) {
        this.authService = authService;
    }

    @GetMapping("/login")
    public String loginPage(Authentication authentication) {
        if (isAuthenticated(authentication)) {
            return GlobalModelAdvice.isAdmin(authentication) ? "redirect:/admin/dashboard" : "redirect:/";
        }
        return "auth/login";
    }

    @GetMapping("/register")
    public String registerPage(Authentication authentication, Model model) {
        if (isAuthenticated(authentication)) {
            return GlobalModelAdvice.isAdmin(authentication) ? "redirect:/admin/dashboard" : "redirect:/";
        }
        if (!model.containsAttribute("registerRequest")) {
            model.addAttribute("registerRequest", new RegisterRequest());
        }
        return "auth/register";
    }

    @PostMapping("/register")
    public String processRegister(
            @Valid @ModelAttribute("registerRequest") RegisterRequest registerRequest,
            BindingResult bindingResult,
            @RequestParam(value = "confirmPassword", required = false) String confirmPassword,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        if (confirmPassword != null
                && (registerRequest.getPassword() == null || !registerRequest.getPassword().equals(confirmPassword))) {
            bindingResult.rejectValue("password", "password.mismatch", "Passwords do not match");
            model.addAttribute("confirmPasswordError", "Passwords do not match");
        }

        if (bindingResult.hasErrors()) {
            return "auth/register";
        }

        try {
            authService.register(registerRequest);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Account created successfully! Please sign in with your credentials.");
            return "redirect:/login?registered";
        } catch (ConflictException ex) {
            String message = ex.getMessage() != null ? ex.getMessage() : "Account already exists";
            String lower = message.toLowerCase();
            if (lower.contains("username")) {
                bindingResult.rejectValue("username", "conflict.username", message);
            } else if (lower.contains("email")) {
                bindingResult.rejectValue("email", "conflict.email", message);
            }
            model.addAttribute("errorMessage", message);
            return "auth/register";
        } catch (BadRequestException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            return "auth/register";
        }
    }

    private boolean isAuthenticated(Authentication authentication) {
        return authentication != null
                && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken);
    }
}
