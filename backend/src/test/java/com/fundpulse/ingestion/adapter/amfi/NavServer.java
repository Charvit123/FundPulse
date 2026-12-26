package com.fundpulse.ingestion.adapter.amfi;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** A local stand-in for AMFI's server. Every scheme and value it serves is invented. */
public class NavServer implements AutoCloseable {

    /** @param stall whether the connection stays open without sending the body */
    public record Answer(int status, String body, Map<String, String> headers, boolean stall) {

        public static Answer ok(String body) {
            return new Answer(200, body, Map.of(), false);
        }

        public static Answer status(int status) {
            return new Answer(status, "", Map.of(), false);
        }
    }

    private final HttpServer server;
    private final Deque<Answer> next = new ArrayDeque<>();
    private final AtomicInteger requests = new AtomicInteger();

    public NavServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
        server.setExecutor(Executors.newCachedThreadPool(runnable -> {
            Thread thread = new Thread(runnable, "nav-server");
            thread.setDaemon(true);
            return thread;
        }));
        server.createContext("/", exchange -> {
            requests.incrementAndGet();
            Answer answer;
            synchronized (next) {
                // The last answer stays, so that every later request gets it too.
                answer = next.size() > 1 ? next.poll() : next.peek();
            }
            byte[] body = answer.body().getBytes(StandardCharsets.UTF_8);
            answer.headers().forEach((name, value) -> exchange.getResponseHeaders().set(name, value));
            exchange.sendResponseHeaders(answer.status(), answer.stall() ? 100 : body.length == 0 ? -1 : body.length);
            if (answer.stall()) {
                exchange.getResponseBody().flush();
                return;
            }
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }

    public void answer(Answer... answers) {
        synchronized (next) {
            next.clear();
            next.addAll(List.of(answers));
        }
        requests.set(0);
    }

    public int requests() {
        return requests.get();
    }

    public String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/spages/NAVAll.txt";
    }

    /** A file in AMFI's layout with the given rows. */
    public static String file(String... rows) {
        return AmfiNavFormat.HEADER + "\r\n \r\nOpen Ended Schemes(Equity Scheme - Large Cap Fund)\r\n \r\n"
                + "Demo Alpha Mutual Fund\r\n \r\n" + String.join("\r\n", rows) + "\r\n";
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
