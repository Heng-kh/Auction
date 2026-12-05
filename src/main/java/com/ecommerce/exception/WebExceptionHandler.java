package com.ecommerce.exception;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.LocalDateTime;

@Order(Ordered.LOWEST_PRECEDENCE)
@ControllerAdvice(basePackages = "com.ecommerce.controller.web")
public class WebExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    public ModelAndView handleNotFound(ResourceNotFoundException ex, HttpServletRequest request) {
        return buildErrorView(HttpStatus.NOT_FOUND, "Resource Not Found", ex.getMessage(), request);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ModelAndView handleNoResourceFound(NoResourceFoundException ex, HttpServletRequest request) {
        return buildErrorView(HttpStatus.NOT_FOUND, "Page Not Found", ex.getMessage(), request);
    }

    @ExceptionHandler(BadRequestException.class)
    public ModelAndView handleBadRequest(BadRequestException ex, HttpServletRequest request) {
        return buildErrorView(HttpStatus.BAD_REQUEST, "Invalid Request", ex.getMessage(), request);
    }

    @ExceptionHandler(ConflictException.class)
    public ModelAndView handleConflict(ConflictException ex, HttpServletRequest request) {
        return buildErrorView(HttpStatus.CONFLICT, "Conflict", ex.getMessage(), request);
    }

    @ExceptionHandler(UnauthorizedException.class)
    public ModelAndView handleUnauthorized(UnauthorizedException ex, HttpServletRequest request) {
        return buildErrorView(HttpStatus.UNAUTHORIZED, "Unauthorized", ex.getMessage(), request);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ModelAndView handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        return buildErrorView(HttpStatus.FORBIDDEN, "Access Denied",
                "You do not have permission to access this resource.", request);
    }

    @ExceptionHandler(Exception.class)
    public ModelAndView handleGeneral(Exception ex, HttpServletRequest request) {
        return buildErrorView(HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected Error",
                ex.getMessage() != null ? ex.getMessage() : "An unexpected error occurred.", request);
    }

    private ModelAndView buildErrorView(HttpStatus status, String title, String message, HttpServletRequest request) {
        ModelAndView mav = new ModelAndView("error", status);
        mav.addObject("status", status.value());
        mav.addObject("error", title);
        mav.addObject("errorTitle", title);
        mav.addObject("message", message);
        mav.addObject("errorMessage", message);
        mav.addObject("path", request != null ? request.getRequestURI() : "");
        mav.addObject("timestamp", LocalDateTime.now());
        return mav;
    }
}
