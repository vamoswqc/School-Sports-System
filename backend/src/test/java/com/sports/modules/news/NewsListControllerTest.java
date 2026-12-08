package com.sports.modules.news;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.sports.common.exception.GlobalExceptionHandler;
import com.sports.modules.news.controller.NewsController;
import com.sports.modules.news.service.NewsService;
import com.sports.modules.news.vo.NewsVO;
import com.sports.security.domain.LoginUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class NewsListControllerTest {
    private NewsService news;
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        news = mock(NewsService.class);
        when(news.pageNewsVO(eq(1), eq(10), nullable(String.class), nullable(String.class), nullable(Integer.class)))
                .thenReturn(new Page<NewsVO>(1, 10));
        mvc = MockMvcBuilders.standaloneSetup(new NewsController(news))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @ParameterizedTest
    @CsvSource(value = {
            "ADMIN,OMITTED,NULL", "ADMIN,EMPTY,NULL", "ADMIN,0,0", "ADMIN,1,1", "ADMIN,2,2",
            "EVENT_ADMIN,OMITTED,NULL", "EVENT_ADMIN,EMPTY,NULL", "EVENT_ADMIN,0,0", "EVENT_ADMIN,2,2",
            "TEACHER,OMITTED,1", "TEACHER,0,1", "TEACHER,2,1",
            "STUDENT,OMITTED,1", "STUDENT,EMPTY,1", "STUDENT,0,1", "STUDENT,2,1"
    }, nullValues = "NULL")
    void listAcceptsOptionalStatusAndRestrictsNonAdminsToPublished(String role, String status, Integer expected) throws Exception {
        LoginUser user = new LoginUser();
        user.setUserId(1L);
        user.setRole(role);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));

        MockHttpServletRequestBuilder request = get("/api/news").param("current", "1").param("size", "10");
        if (!"OMITTED".equals(status)) request.param("status", "EMPTY".equals(status) ? "" : status);
        mvc.perform(request).andExpect(status().isOk()).andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.records").isArray());
        verify(news).pageNewsVO(1, 10, null, null, expected);
    }
}
