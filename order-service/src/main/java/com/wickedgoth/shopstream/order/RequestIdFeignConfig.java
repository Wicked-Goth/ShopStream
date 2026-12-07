package com.wickedgoth.shopstream.order;

import feign.RequestInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Configuration
public class RequestIdFeignConfig {
    @Bean
    RequestInterceptor forwardRequestId() {
        return template -> {
            if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
                String requestId = attributes.getRequest().getHeader("X-Request-Id");
                if (requestId != null && !requestId.isBlank()) {
                    template.header("X-Request-Id", requestId);
                }
            }
        };
    }
}
