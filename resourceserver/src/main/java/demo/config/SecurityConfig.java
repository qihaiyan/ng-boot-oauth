package demo.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    SecurityFilterChain protectedResourceMetadataSecurityFilterChain(HttpSecurity http) throws Exception {
        // RFC 9728 元数据端点必须匿名可达：客户端正是靠它在持有 token 之前发现授权服务器
        http
                .securityMatcher("/.well-known/oauth-protected-resource")
                .authorizeHttpRequests(authorize -> authorize.anyRequest().permitAll());
        return http.build();
    }

    @Bean
    SecurityFilterChain mcpSecurityFilterChain(HttpSecurity http) throws Exception {
        http
                .securityMatcher("/mcp")
                .authorizeHttpRequests(authorize ->
                        authorize.requestMatchers("/mcp").authenticated()
                )
                .cors(Customizer.withDefaults())
                .csrf(csrf -> csrf.disable())
                .oauth2ResourceServer(oauth2ResourceServer ->
                        oauth2ResourceServer
                                .jwt(Customizer.withDefaults())
                                // MCP 规范：401 必须返回 WWW-Authenticate: Bearer resource_metadata=...，
                                // 客户端据此找到 /.well-known/oauth-protected-resource 并启动 OAuth 授权
                                .authenticationEntryPoint((request, response, authException) -> {
                                    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                                    response.setHeader("WWW-Authenticate",
                                            "Bearer resource_metadata=\"" + metadataUrl(request) + "\"");
                                })
                );
        return http.build();
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) {
        http
                .securityMatcher("/messages/**")
                .authorizeHttpRequests(authorize ->
                        authorize.requestMatchers("/messages/**").authenticated()
                )
                .cors(Customizer.withDefaults())
                .oauth2ResourceServer(oauth2ResourceServer ->
                        oauth2ResourceServer.jwt(Customizer.withDefaults())
                );
        return http.build();
    }

    private static String metadataUrl(HttpServletRequest request) {
        // 按当前请求的 host:port 构建元数据地址，避免硬编码
        StringBuilder url = new StringBuilder()
                .append(request.getScheme()).append("://").append(request.getServerName());
        if (request.getServerPort() != -1) {
            url.append(":").append(request.getServerPort());
        }
        url.append(request.getContextPath()).append("/.well-known/oauth-protected-resource");
        return url.toString();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        CorsConfiguration config = new CorsConfiguration();
        config.addAllowedHeader("*");
        config.addAllowedMethod("*");
        config.addAllowedOrigin("http://localhost:4200");
        config.setAllowCredentials(true);
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
