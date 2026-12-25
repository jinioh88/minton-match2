package com.minton.match.common.web;

import tools.jackson.databind.ObjectMapper;
import com.minton.match.common.error.ErrorCode;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

/**
 * Spring Security가 막은 요청도 {@link ApiErrorResponse} 형식으로 돌려준다.
 *
 * <p>예외 처리기는 컨트롤러에 닿은 요청만 다루므로, 그전에 막히는 요청은 여기서 쓴다.
 */
@Component
public class SecurityErrorWriter {

    private final ObjectMapper objectMapper;

    public SecurityErrorWriter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public void write(HttpServletResponse response, ErrorCode errorCode) throws IOException {
        response.setStatus(errorCode.status().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(
                response.getWriter(), new ApiErrorResponse(errorCode.code(), errorCode.message()));
    }
}
