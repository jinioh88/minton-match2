package com.minton.match.common.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 코드에서 만드는 OpenAPI 명세의 기본 정보.
 *
 * <p>앱과 웹이 보는 명세는 손으로 쓴 {@code shared/api-spec/openapi.yaml}이다. 여기서 만드는 명세는 둘이 어긋나지 않는지
 * 확인하는 데 쓴다.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI matchOpenApi() {
        return new OpenAPI()
                .info(new Info().title("minton-match API").version("v1").description("배드민턴 매칭 서비스 API"));
    }
}
