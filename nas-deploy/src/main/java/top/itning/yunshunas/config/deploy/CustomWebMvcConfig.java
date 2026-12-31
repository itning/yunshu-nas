package top.itning.yunshunas.config.deploy;

import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.Arrays;
import java.util.List;

/**
 * CORS 配置。
 * <p>默认不放开跨域（前后端同源部署，管理端静态资源由本服务直接托管）。
 * 如确需跨域，通过配置 {@code nas.cors.allowed-origins}（逗号分隔的完整 Origin，如
 * {@code https://nas.example.com}）显式声明白名单，禁止 "*" + credentials 的组合。</p>
 *
 * @author itning
 * @since 2020/9/5 20:00
 */
@Configuration
public class CustomWebMvcConfig implements WebMvcConfigurer {

    private final List<String> allowedOrigins;

    public CustomWebMvcConfig(@Value("${nas.cors.allowed-origins:}") String allowedOrigins) {
        this.allowedOrigins = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(StringUtils::isNotBlank)
                .toList();
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        if (allowedOrigins.isEmpty()) {
            return;
        }
        String[] allMethod = Arrays.stream(HttpMethod.values()).map(HttpMethod::name).toArray(String[]::new);
        registry.addMapping("/**")
                .allowedOrigins(allowedOrigins.toArray(String[]::new))
                .allowCredentials(true)
                .allowedMethods(allMethod)
                .maxAge(86400);
    }
}
