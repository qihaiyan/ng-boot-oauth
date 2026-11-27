package demo.web.authentication;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.OidcScopes;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2ClientAuthenticationToken;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2DeviceAuthorizationRequestAuthenticationToken;
import org.springframework.security.oauth2.server.authorization.web.authentication.OAuth2DeviceAuthorizationRequestAuthenticationConverter;
import org.springframework.security.web.authentication.AuthenticationConverter;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 设备授权请求转换器：客户端未携带 scope 时，以其注册的 scope 作为默认值。
 *
 * <p>RFC 6749 第 3.3 节（经 RFC 8628 第 3.1 节引用）要求：客户端省略 scope 时，
 * 授权服务器必须使用预先定义的默认值，或以 invalid_scope 拒绝请求。
 * 框架默认的设备授权流程此时会保存空的 scope 集合，同意页因此没有可选项，
 * 最终以 access_denied 结束。</p>
 *
 * <p>这里取客户端注册的 scope 作为默认值，并排除设备码流程不支持的 openid。
 * 设备码流程始终展示同意页，实际授予的权限仍由用户确认。</p>
 */
public final class DeviceScopeDefaultingAuthenticationConverter implements AuthenticationConverter {

    private static final AuthenticationConverter DELEGATE =
            new OAuth2DeviceAuthorizationRequestAuthenticationConverter();

    @Override
    public Authentication convert(HttpServletRequest request) {
        Authentication authentication = DELEGATE.convert(request);
        if (!(authentication instanceof OAuth2DeviceAuthorizationRequestAuthenticationToken deviceAuthorizationRequest)
                || !deviceAuthorizationRequest.getScopes().isEmpty()) {
            return authentication;
        }
        if (!(deviceAuthorizationRequest.getPrincipal() instanceof OAuth2ClientAuthenticationToken clientPrincipal)
                || clientPrincipal.getRegisteredClient() == null) {
            // 客户端未通过认证：保持原样，交由后续的客户端校验报错
            return authentication;
        }
        Set<String> defaultScopes = new LinkedHashSet<>(clientPrincipal.getRegisteredClient().getScopes());
        defaultScopes.remove(OidcScopes.OPENID);
        return new OAuth2DeviceAuthorizationRequestAuthenticationToken(
                clientPrincipal,
                deviceAuthorizationRequest.getAuthorizationUri(),
                defaultScopes,
                deviceAuthorizationRequest.getAdditionalParameters());
    }
}
