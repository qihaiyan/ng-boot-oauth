package demo.mcp;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * RFC 9728 受保护资源元数据端点。
 *
 * <p>MCP 客户端访问 {@code /mcp} 收到 401 后，会请求
 * {@code /.well-known/oauth-protected-resource} 发现上游授权服务器，
 * 再走授权码 + PKCE 流程。{@code authorization_servers} 指向本项目的 authserver。</p>
 */
@RestController
public class ProtectedResourceMetadataController {

    private final String resource;
    private final String authorizationServer;

    public ProtectedResourceMetadataController(
            @Value("${mcp.resource}") String resource,
            @Value("${mcp.authorization-server}") String authorizationServer) {
        this.resource = resource;
        this.authorizationServer = authorizationServer;
    }

    @GetMapping(value = "/.well-known/oauth-protected-resource", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> protectedResourceMetadata() {
        return Map.of(
                "resource", this.resource,
                "authorization_servers", List.of(this.authorizationServer));
    }
}
