package com.ecommerce.controller.api;

import com.ecommerce.entity.Role;
import com.ecommerce.exception.UnauthorizedException;
import org.springframework.security.core.Authentication;

/**
 * Shared authentication inspection helpers for REST API controllers.
 */
final class ApiAuthUtils {

    private ApiAuthUtils() {
    }

    static boolean isAdmin(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> Role.ROLE_ADMIN.name().equals(authority.getAuthority()));
    }

    static String requireUsername(Authentication authentication) {
        if (authentication == null || authentication.getName() == null || authentication.getName().isBlank()) {
            throw new UnauthorizedException("Authentication is required");
        }
        return authentication.getName();
    }
}
