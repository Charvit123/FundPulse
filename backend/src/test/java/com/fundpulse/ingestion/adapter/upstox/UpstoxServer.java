package com.fundpulse.ingestion.adapter.upstox;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.zip.GZIPOutputStream;

/** A local stand-in for Upstox, in the layout of its documentation. Every stock and price it serves is invented. */
public class UpstoxServer implements AutoCloseable {

    public static final String TOKEN = "only-for-tests";
    private static final String INSTRUMENTS = "/NSE.json.gz";

    private final HttpServer server;
    private final Map<String, String> answers = new ConcurrentHashMap<>();
    private final Map<String, Integer> refusals = new ConcurrentHashMap<>();
    private final List<String> requests = new CopyOnWriteArrayList<>();
    private volatile boolean tokenSentForInstruments;

    public UpstoxServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
        server.createContext("/", this::handle);
        server.start();
    }

    private void handle(HttpExchange exchange) throws IOException {
        String request = URLDecoder.decode(exchange.getRequestURI().toString(), StandardCharsets.UTF_8);
        requests.add(request);
        String token = exchange.getRequestHeaders().getFirst("Authorization");
        boolean instruments = request.equals(INSTRUMENTS);
        if (instruments && token != null) {
            tokenSentForInstruments = true;
        }
        String body = find(answers, request);
        Integer refusal = find(refusals, request);
        int status = !instruments && !("Bearer " + TOKEN).equals(token) ? 401
                : refusal != null ? refusal : body == null ? 404 : 200;
        byte[] bytes = (status == 200 ? body : "{\"status\":\"error\"}").getBytes(StandardCharsets.UTF_8);
        if (instruments) {
            bytes = zip(bytes);
        }
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private static <T> T find(Map<String, T> values, String request) {
        return values.entrySet().stream().filter(entry -> request.contains(entry.getKey())).map(Map.Entry::getValue)
                .findFirst().orElse(null);
    }

    private static byte[] zip(byte[] bytes) throws IOException {
        ByteArrayOutputStream zipped = new ByteArrayOutputStream();
        try (GZIPOutputStream out = new GZIPOutputStream(zipped)) {
            out.write(bytes);
        }
        return zipped.toByteArray();
    }

    /** Answers every request whose address contains the text. */
    public UpstoxServer answer(String addressPart, String body) {
        answers.put(addressPart, body);
        refusals.remove(addressPart);
        return this;
    }

    public UpstoxServer refuse(String addressPart, int status) {
        refusals.put(addressPart, status);
        return this;
    }

    public UpstoxServer instruments(String... rows) {
        return answer(INSTRUMENTS, "[" + String.join(",", rows) + "]");
    }

    public UpstoxServer quotes(String... rows) {
        return answer("/v3/market-quote/quotes", success("{" + String.join(",", rows) + "}"));
    }

    public UpstoxServer events(String isin, String... rows) {
        return answer("/v2/fundamentals/" + isin + "/corporate-actions", success("[" + String.join(",", rows) + "]"));
    }

    public UpstoxServer candles(String isin, String... rows) {
        return answer("/v3/historical-candle/NSE_EQ|" + isin + "/",
                success("{\"candles\":[" + String.join(",", rows) + "]}"));
    }

    public void reset() {
        answers.clear();
        refusals.clear();
        requests.clear();
        tokenSentForInstruments = false;
    }

    /** With the special characters decoded. */
    public List<String> requests() {
        return List.copyOf(requests);
    }

    public boolean tokenSentForInstruments() {
        return tokenSentForInstruments;
    }

    public String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    public String instrumentsUrl() {
        return url() + INSTRUMENTS;
    }

    public static String instrument(String isin, String symbol, String series) {
        return """
                {"segment":"NSE_EQ","name":"%s LIMITED","exchange":"NSE","isin":"%s","instrument_type":"%s",
                 "instrument_key":"NSE_EQ|%s","lot_size":1,"trading_symbol":"%s"}"""
                .formatted(symbol, isin, series, isin, symbol);
    }

    public static String quote(String isin, String symbol, String price, String previousClose, String tradedAt) {
        return """
                "NSE_EQ:%s":{"instrument_token":"NSE_EQ|%s","symbol":"%s","last_price":%s,"volume":1200,
                 "last_trade_time":"%d","prev_close_price":%s}"""
                .formatted(symbol, isin, symbol, price, Instant.parse(tradedAt).toEpochMilli(), previousClose);
    }

    public static String event(String name, String date) {
        return "{\"name\":\"%s\",\"expiry_date\":\"%s\",\"event_details\":[]}".formatted(name, date);
    }

    public static String candle(String day, String close) {
        return "[\"%sT00:00:00+05:30\",%s,%s,%s,%s,5000,0]".formatted(day, close, close, close, close);
    }

    private static String success(String data) {
        return "{\"status\":\"success\",\"data\":" + data + "}";
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
