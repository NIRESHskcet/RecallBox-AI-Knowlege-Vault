package com.recallbox.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.recallbox.exception.GlobalExceptionHandler;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

/** Writes the standard error body from servlet-filter level code (security entry points, rate limiter). */
@Component
public class ApiErrorWriter {

    private final ObjectMapper mapper;

    public ApiErrorWriter(ObjectMapper mapper) { this.mapper = mapper; }

    public void write(HttpServletRequest req, HttpServletResponse resp, HttpStatus status, String code, String message) throws IOException {
        resp.setStatus(status.value());
        resp.setContentType(MediaType.APPLICATION_JSON_VALUE);
        resp.setCharacterEncoding("UTF-8");
        mapper.writeValue(resp.getWriter(), GlobalExceptionHandler.body(status, code, message, req.getRequestURI(), null, null));
    }
}
