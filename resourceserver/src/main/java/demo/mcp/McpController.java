package demo.mcp;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 最小可用的 MCP Streamable HTTP 端点（JSON-RPC 2.0）。
 *
 * <p>只实现 MCP 客户端握手与工具调用所需的最小方法集：
 * initialize / notifications/initialized / tools/list / tools/call / ping，
 * 用于演示 MCP 客户端完成 OAuth 授权后携带 access_token 调用受保护资源。</p>
 */
@RestController
public class McpController {

    private static final String SERVER_NAME = "ng-boot-oauth-mcp";
    private static final String SERVER_VERSION = "1.0.0";
    private static final String DEFAULT_PROTOCOL_VERSION = "2025-06-18";
    private static final Set<String> SUPPORTED_PROTOCOL_VERSIONS =
            Set.of("2024-11-05", "2025-03-26", "2025-06-18");

    @PostMapping(value = "/mcp", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> handle(@RequestBody Map<String, Object> request,
                                                      @AuthenticationPrincipal Jwt jwt) {
        String method = (String) request.get("method");
        if (method == null) {
            return jsonRpcError(null, -32600, "Invalid Request: missing method");
        }
        // 无 id 的消息是通知，按 JSON-RPC 2.0 / MCP 规范返回 202 且不携带响应体
        Object id = request.get("id");
        if (id == null) {
            return ResponseEntity.accepted().build();
        }

        return switch (method) {
            case "initialize" -> jsonRpcResult(id, initializeResult(request));
            case "ping" -> jsonRpcResult(id, Map.of());
            case "tools/list" -> jsonRpcResult(id, Map.of("tools", tools()));
            case "tools/call" -> jsonRpcResult(id, callTool(request, jwt));
            default -> jsonRpcError(id, -32601, "Method not found: " + method);
        };
    }

    private Map<String, Object> initializeResult(Map<String, Object> request) {
        // 回显客户端申报且本服务器支持的协议版本，否则回落到最新版本
        String requested = null;
        Object params = request.get("params");
        if (params instanceof Map<?, ?> paramMap) {
            Object version = paramMap.get("protocolVersion");
            if (version instanceof String value) {
                requested = value;
            }
        }
        String protocolVersion = SUPPORTED_PROTOCOL_VERSIONS.contains(requested)
                ? requested
                : DEFAULT_PROTOCOL_VERSION;

        return Map.of(
                "protocolVersion", protocolVersion,
                "capabilities", Map.of("tools", Map.of("listChanged", false)),
                "serverInfo", Map.of("name", SERVER_NAME, "version", SERVER_VERSION),
                "instructions", "OAuth2 demo MCP server protected by ng-boot-oauth authserver. "
                        + "Call get_messages to read the protected resource, or echo to verify your token works.");
    }

    private List<Map<String, Object>> tools() {
        return List.of(
                Map.of(
                        "name", "echo",
                        "description", "Echo back the provided message, proving the access token is accepted.",
                        "inputSchema", Map.of(
                                "type", "object",
                                "properties", Map.of(
                                        "message", Map.of("type", "string", "description", "Message to echo")),
                                "required", List.of("message"))),
                Map.of(
                        "name", "get_messages",
                        "description", "Read the protected messages resource and show who the token belongs to.",
                        "inputSchema", Map.of("type", "object", "properties", Map.of())));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> callTool(Map<String, Object> request, Jwt jwt) {
        Map<String, Object> params = (Map<String, Object>) request.getOrDefault("params", Map.of());
        String name = (String) params.get("name");
        Map<String, Object> arguments = (Map<String, Object>) params.getOrDefault("arguments", Map.of());

        if ("echo".equals(name)) {
            String message = String.valueOf(arguments.getOrDefault("message", ""));
            return toolResult("Echo: " + message);
        }
        if ("get_messages".equals(name)) {
            // 展示资源服务器已解析的 JWT 主体与授权 scope
            String subject = jwt != null ? jwt.getSubject() : "anonymous";
            Object scope = jwt != null ? jwt.getClaimAsStringList("scope") : List.of();
            String text = "Messages: [Message 1, Message 2, Message 3]\n"
                    + "Token subject: " + subject + "\n"
                    + "Token scope: " + scope;
            return toolResult(text);
        }
        // 未知工具：按 MCP 规范在 result 中标记 isError，而非抛 JSON-RPC 协议错误
        return Map.of(
                "content", List.of(Map.of("type", "text", "text", "Unknown tool: " + name)),
                "isError", true);
    }

    private Map<String, Object> toolResult(String text) {
        return Map.of(
                "content", List.of(Map.of("type", "text", "text", text)),
                "isError", false);
    }

    private ResponseEntity<Map<String, Object>> jsonRpcResult(Object id, Map<String, Object> result) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("jsonrpc", "2.0");
        response.put("id", id);
        response.put("result", result);
        return ResponseEntity.ok(response);
    }

    private ResponseEntity<Map<String, Object>> jsonRpcError(Object id, int code, String message) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("jsonrpc", "2.0");
        response.put("id", id);
        response.put("error", Map.of("code", code, "message", message));
        return ResponseEntity.status(id == null ? HttpStatus.BAD_REQUEST : HttpStatus.OK).body(response);
    }
}
