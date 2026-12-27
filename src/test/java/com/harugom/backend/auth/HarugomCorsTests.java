package com.harugom.backend.auth;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {"spring.datasource.url=jdbc:h2:mem:harugom-cors;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "server.address=127.0.0.1"})
class HarugomCorsTests {
    private static final String ORIGIN = "https://harugom.vercel.app";
    private static final HttpClient CLIENT = HttpClient.newHttpClient();

    @LocalServerPort
    private int port;

    private HttpResponse<Void> check(String origin, String method) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(
            "http://127.0.0.1:" + port + (method == null ? "/api/v1/auth/me" : "/api/v1/diaries")))
            .header("Origin", origin);
        if (method != null) {
            request.method("OPTIONS", HttpRequest.BodyPublishers.noBody())
                .header("Access-Control-Request-Method", method)
                .header("Access-Control-Request-Headers", "authorization,content-type,idempotency-key");
        }
        return CLIENT.send(request.build(), HttpResponse.BodyHandlers.discarding());
    }

    @Test
    void acceptsPreflightForSupportedMethods() throws Exception {
        for (String method : List.of("GET", "POST", "PATCH", "DELETE")) {
            HttpResponse<Void> response = check(ORIGIN, method);
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.headers().firstValue("Access-Control-Allow-Origin")).contains(ORIGIN);
            assertThat(response.headers().firstValue("Access-Control-Allow-Methods").orElse("")).contains(method);
            assertThat(response.headers().firstValue("Access-Control-Allow-Headers").orElse("").toLowerCase())
                .contains("authorization", "content-type", "idempotency-key");
        }
    }

    @Test
    void rejectsUnknownOrigins() throws Exception {
        HttpResponse<Void> response = check("https://unrelated.vercel.app", "POST");
        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(response.headers().firstValue("Access-Control-Allow-Origin")).isEmpty();
    }

    @Test
    void authenticationStillRequired() throws Exception {
        HttpResponse<Void> response = check(ORIGIN, null);
        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.headers().firstValue("Access-Control-Allow-Origin")).contains(ORIGIN);
    }
}
