package br.edu.tcc.atividades.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.http.HttpTimeoutException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

class GeminiConfigTest {

    private static final long READ_TIMEOUT_MS = 300;

    private final AtomicInteger requisicoesRecebidas = new AtomicInteger();
    private final ExecutorService executorServidor = Executors.newCachedThreadPool();

    private HttpServer servidor;
    private RestClient restClient;

    @BeforeEach
    void setUp() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/lento", exchange -> {
            requisicoesRecebidas.incrementAndGet();
            dormir(2_000);
            responder(exchange, 200);
        });
        servidor.createContext("/indisponivel", exchange -> {
            requisicoesRecebidas.incrementAndGet();
            responder(exchange, 503);
        });
        servidor.setExecutor(executorServidor);
        servidor.start();

        GeminiProperties geminiProperties = new GeminiProperties(
            "chave-de-teste", "modelo", null, "http://127.0.0.1:" + servidor.getAddress().getPort(),
            1_000, READ_TIMEOUT_MS, 30_000, 3, 1_000, 2_000);
        restClient = new GeminiConfig(geminiProperties).geminiRestClient();
    }

    @AfterEach
    void tearDown() {
        servidor.stop(0);
        executorServidor.shutdownNow();
    }

    @Test
    void geminiRestClient_deveInterromperLeituraAoAtingirReadTimeout() {
        long inicio = System.nanoTime();

        assertThatThrownBy(() -> restClient.post().uri("/lento").retrieve().toBodilessEntity())
            .isInstanceOf(ResourceAccessException.class)
            .hasRootCauseInstanceOf(HttpTimeoutException.class);

        long decorridoMs = (System.nanoTime() - inicio) / 1_000_000;
        assertThat(decorridoMs).isLessThan(1_500);
        assertThat(requisicoesRecebidas).hasValue(1);
    }

    @Test
    void geminiRestClient_naoDeveRepetirAutomaticamenteRespostas503() {
        assertThatThrownBy(() -> restClient.post().uri("/indisponivel").retrieve().toBodilessEntity())
            .isInstanceOf(HttpServerErrorException.ServiceUnavailable.class);

        assertThat(requisicoesRecebidas).hasValue(1);
    }

    private static void responder(HttpExchange exchange, int status) throws IOException {
        exchange.getRequestBody().readAllBytes();
        exchange.sendResponseHeaders(status, -1);
        exchange.close();
    }

    private static void dormir(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }
}
