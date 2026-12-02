package com.vecv.snop.api;

import com.vecv.snop.api.dto.IndentDtos.CellSaveRequest;
import com.vecv.snop.api.dto.IndentDtos.IndentCell;
import com.vecv.snop.service.IdentityService;
import com.vecv.snop.service.IndentCommandService;
import com.vecv.snop.service.IndentReadService;
import java.math.BigDecimal;
import org.springframework.core.MethodParameter;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class IndentLineDecimalApiTest {

    @Test
    void updateCellPreservesFourFractionalDigitsAcrossJsonBoundary() throws Exception {
        IdentityService identities = mock(IdentityService.class);
        IndentReadService reads = mock(IndentReadService.class);
        IndentCommandService commands = mock(IndentCommandService.class);
        when(commands.saveCell(eq("D-1"), eq("C-1"), eq("L-1"), eq("2026-M08-PW1"), any()))
                .thenAnswer(invocation -> {
                    CellSaveRequest request = invocation.getArgument(4);
                    return new IndentCell("F-1", "DomDealerIndent", "2026-M08-PW1", "P-1", "D-1",
                            request.value(), 1, null);
                });
        MockMvc mvc = MockMvcBuilders.standaloneSetup(
                                new IndentLineController(identities, reads, commands))
                                .setCustomArgumentResolvers(new HandlerMethodArgumentResolver() {
                                        @Override
                                        public boolean supportsParameter(MethodParameter parameter) {
                                                return parameter.hasParameterAnnotation(AuthenticationPrincipal.class)
                                                                && Jwt.class.isAssignableFrom(parameter.getParameterType());
                                        }

                                        @Override
                                        public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer container,
                                                                                                  NativeWebRequest request, WebDataBinderFactory binderFactory) {
                                                return Jwt.withTokenValue("test-token")
                                                        .header("alg", "none")
                                                        .claim("sub", "test-user")
                                                        .build();
                                        }
                                })
                                .build();

        String response = mvc.perform(put(
                        "/dealers/D-1/cycles/C-1/indent-lines/L-1/cells/2026-M08-PW1")
                        .contentType("application/json")
                        .content("{\"value\":12.3456,\"expectedVersion\":0}"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andReturn().getResponse().getContentAsString();

        assertThat(response).contains("\"value\":12.3456");

        String integralResponse = mvc.perform(put(
                        "/dealers/D-1/cycles/C-1/indent-lines/L-1/cells/2026-M08-PW1")
                        .contentType("application/json")
                        .content("{\"value\":42,\"expectedVersion\":1}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(integralResponse).contains("\"value\":42");
    }
}