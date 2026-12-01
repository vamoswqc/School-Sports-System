package com.sports.common.config;

import com.sports.common.exception.BusinessException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class PaginationRequestConfig implements WebMvcConfigurer {
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                validate(request.getParameter("current"), Integer.MAX_VALUE);
                validate(request.getParameter("size"), 500);
                return true;
            }
        }).addPathPatterns("/api/**");
    }

    private static void validate(String value, int max) {
        if (value == null || value.isBlank()) {
            return;
        }
        try {
            int number = Integer.parseInt(value);
            if (number > 0 && number <= max) {
                return;
            }
        } catch (NumberFormatException ignored) {
        }
        throw new BusinessException("页码必须为正整数，每页最多500条");
    }
}
