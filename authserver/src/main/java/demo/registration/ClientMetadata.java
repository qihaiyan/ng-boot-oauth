package demo.registration;

import java.util.List;

/**
 * RFC 7591 动态客户端注册请求体。
 *
 * <p>字段名遵循 RFC 7591 定义的 snake_case 序列化格式，
 * 供尚未持有凭证的 MCP 客户端在首次授权前自助注册。</p>
 */
public record ClientMetadata(
        String client_name,
        List<String> redirect_uris,
        List<String> grant_types,
        List<String> response_types,
        String token_endpoint_auth_method,
        String scope) {
}
