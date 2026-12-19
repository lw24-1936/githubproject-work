package com.openradar.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {
    @Bean
    public OpenAPI openAPI() {
        return new OpenAPI().info(new Info()
                .title("OpenRadar API")
                .version("1.0.0")
                .description("四类榜单共用展示规范，但分别使用当前 Star、Trending 周增量、官方 Star History 日增量。"));
    }
}

