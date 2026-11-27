package demo.registration;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * RFC 7591 动态客户端注册端点，为 MCP 客户端（Claude Desktop、Cursor 等）提供自助注册。
 *
 * <p>MCP 授权规范假定客户端在授权服务器上没有预置凭证，会先调用
 * {@code POST /oauth/register} 换取 client_id，再走授权码 + PKCE 流程。
 * Spring Authorization Server 不内置该端点，这里手动实现，
 * 注册结果通过 {@link RegisteredClientRepository} 与静态客户端落在同一张表里。</p>
 */
@RestController
public class DynamicClientRegistrationController {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    /** 本授权服务器开放给动态注册的授权类型。 */
    private static final Map<String, AuthorizationGrantType> SUPPORTED_GRANT_TYPES = Map.of(
            AuthorizationGrantType.AUTHORIZATION_CODE.getValue(), AuthorizationGrantType.AUTHORIZATION_CODE,
            AuthorizationGrantType.REFRESH_TOKEN.getValue(), AuthorizationGrantType.REFRESH_TOKEN,
            AuthorizationGrantType.CLIENT_CREDENTIALS.getValue(), AuthorizationGrantType.CLIENT_CREDENTIALS);

    /** 本授权服务器开放给动态注册的客户端认证方式。 */
    private static final Map<String, ClientAuthenticationMethod> SUPPORTED_AUTH_METHODS = Map.of(
            ClientAuthenticationMethod.NONE.getValue(), ClientAuthenticationMethod.NONE,
            ClientAuthenticationMethod.CLIENT_SECRET_BASIC.getValue(), ClientAuthenticationMethod.CLIENT_SECRET_BASIC,
            ClientAuthenticationMethod.CLIENT_SECRET_POST.getValue(), ClientAuthenticationMethod.CLIENT_SECRET_POST);

    /** 未申报 scope 时授予的默认 scope，与静态注册的 messaging-client 对齐。 */
    private static final Set<String> DEFAULT_SCOPES = Set.of("message.read", "message.write");

    private final RegisteredClientRepository registeredClientRepository;

    public DynamicClientRegistrationController(RegisteredClientRepository registeredClientRepository) {
        this.registeredClientRepository = registeredClientRepository;
    }

    @PostMapping(value = "/oauth/register",
            consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> register(@RequestBody ClientMetadata metadata) {
        // 授权类型：缺省按 RFC 7591 §2 取 authorization_code + refresh_token
        List<String> requestedGrants = (metadata.grant_types() == null || metadata.grant_types().isEmpty())
                ? List.of(AuthorizationGrantType.AUTHORIZATION_CODE.getValue(),
                        AuthorizationGrantType.REFRESH_TOKEN.getValue())
                : metadata.grant_types();
        Set<AuthorizationGrantType> grantTypes = new HashSet<>();
        for (String grant : requestedGrants) {
            AuthorizationGrantType mapped = SUPPORTED_GRANT_TYPES.get(grant);
            if (mapped == null) {
                throw new ClientRegistrationException("invalid_client_metadata",
                        "Unsupported grant_type: " + grant);
            }
            grantTypes.add(mapped);
        }

        // redirect_uris：授权码流程必填，且必须是绝对 URI
        List<String> redirectUris = new ArrayList<>();
        if (metadata.redirect_uris() != null) {
            for (String uri : metadata.redirect_uris()) {
                if (!isAbsoluteUri(uri)) {
                    throw new ClientRegistrationException("invalid_redirect_uri",
                            "redirect_uris must be absolute URIs: " + uri);
                }
                redirectUris.add(uri);
            }
        }
        if (grantTypes.contains(AuthorizationGrantType.AUTHORIZATION_CODE) && redirectUris.isEmpty()) {
            throw new ClientRegistrationException("invalid_redirect_uri",
                    "redirect_uris is required for the authorization_code grant");
        }

        // 客户端认证方式：缺省按 RFC 7591 §2 取 client_secret_basic，MCP 公共客户端一般申报 none
        String authMethodValue = StringUtils.hasText(metadata.token_endpoint_auth_method())
                ? metadata.token_endpoint_auth_method()
                : ClientAuthenticationMethod.CLIENT_SECRET_BASIC.getValue();
        ClientAuthenticationMethod authMethod = SUPPORTED_AUTH_METHODS.get(authMethodValue);
        if (authMethod == null) {
            throw new ClientRegistrationException("invalid_client_metadata",
                    "Unsupported token_endpoint_auth_method: " + authMethodValue);
        }

        Set<String> scopes = StringUtils.hasText(metadata.scope())
                ? Set.of(metadata.scope().trim().split("\\s+"))
                : DEFAULT_SCOPES;

        String clientId = "mcp-" + randomToken(16);
        RegisteredClient.Builder builder = RegisteredClient.withId(UUID.randomUUID().toString())
                .clientId(clientId)
                .clientName(StringUtils.hasText(metadata.client_name()) ? metadata.client_name() : clientId)
                .clientAuthenticationMethod(authMethod)
                .clientSettings(ClientSettings.builder()
                        // MCP 授权规范强制授权码流程使用 PKCE，公共客户端尤为如此
                        .requireProofKey(true)
                        // 保留授权同意页，可在演示中看到完整的 consent 交互
                        .requireAuthorizationConsent(true)
                        .build());
        grantTypes.forEach(builder::authorizationGrantType);
        redirectUris.forEach(builder::redirectUri);
        scopes.forEach(builder::scope);

        // 机密客户端签发一次性展示的 client_secret；公共客户端（none）无需密钥
        String rawSecret = null;
        if (!ClientAuthenticationMethod.NONE.equals(authMethod)) {
            rawSecret = randomToken(32);
            builder.clientSecret("{noop}" + rawSecret);
        }

        RegisteredClient registeredClient = builder.build();
        this.registeredClientRepository.save(registeredClient);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("client_id", clientId);
        if (rawSecret != null) {
            response.put("client_secret", rawSecret);
            // 0 表示密钥不过期（RFC 7591 §3.2.1）
            response.put("client_secret_expires_at", 0);
        }
        response.put("client_id_issued_at", Instant.now().getEpochSecond());
        response.put("client_name", registeredClient.getClientName());
        response.put("redirect_uris", redirectUris);
        response.put("grant_types", requestedGrants);
        response.put("response_types", List.of("code"));
        response.put("token_endpoint_auth_method", authMethodValue);
        response.put("scope", String.join(" ", scopes));

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @ExceptionHandler(ClientRegistrationException.class)
    public ResponseEntity<Map<String, Object>> onRegistrationError(ClientRegistrationException ex) {
        // RFC 7591 §3.2.2 的错误响应格式
        return ResponseEntity.badRequest().body(Map.of(
                "error", ex.getError(),
                "error_description", ex.getMessage()));
    }

    private static boolean isAbsoluteUri(String uri) {
        if (!StringUtils.hasText(uri)) {
            return false;
        }
        try {
            return URI.create(uri).isAbsolute();
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private static String randomToken(int length) {
        byte[] bytes = new byte[length];
        SECURE_RANDOM.nextBytes(bytes);
        StringBuilder sb = new StringBuilder(length * 2);
        for (byte b : bytes) {
            sb.append(String.format(Locale.ROOT, "%02x", b));
        }
        return sb.toString();
    }

    /** RFC 7591 §3.2.2 定义的注册错误码。 */
    static final class ClientRegistrationException extends RuntimeException {
        private final String error;

        ClientRegistrationException(String error, String message) {
            super(message);
            this.error = error;
        }

        String getError() {
            return this.error;
        }
    }
}
