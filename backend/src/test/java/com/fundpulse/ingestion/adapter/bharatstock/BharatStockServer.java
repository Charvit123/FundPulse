package com.fundpulse.ingestion.adapter.bharatstock;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/** A local stand-in for BharatStock, in the layout of its reference. Every fund and value it serves is invented. */
public class BharatStockServer implements AutoCloseable {

    public static final String KEY = "only-for-tests";

    private final HttpServer server;
    private final Map<String, String> answers = new ConcurrentHashMap<>();
    private final List<String> requests = new CopyOnWriteArrayList<>();
    private volatile int allowed;

    public BharatStockServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
        server.createContext("/", this::handle);
        server.start();
        reset();
    }

    private void handle(HttpExchange exchange) throws IOException {
        String request = exchange.getRequestURI().toString();
        requests.add(request);
        String body = answers.entrySet().stream().filter(entry -> request.contains(entry.getKey()))
                .map(Map.Entry::getValue).findFirst().orElse(null);
        int status = !KEY.equals(exchange.getRequestHeaders().getFirst("X-API-Key")) ? 401
                : requests.size() > allowed ? 429 : body == null ? 404 : 200;
        byte[] bytes = (status == 200 ? body : "{\"detail\":\"refused\"}").getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    /** Answers every request whose address contains the text. */
    public BharatStockServer answer(String addressPart, String body) {
        answers.put(addressPart, body);
        return this;
    }

    /** Refuses with 429 after this many requests, counted from now. */
    public void allow(int count) {
        requests.clear();
        allowed = count;
    }

    public void reset() {
        answers.clear();
        allow(Integer.MAX_VALUE);
    }

    public List<String> requests() {
        return List.copyOf(requests);
    }

    public String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    public static String schemes(String... rows) {
        return "{\"count\":1,\"total\":1,\"limit\":500,\"offset\":0,\"data\":[" + String.join(",", rows) + "]}";
    }

    public static String scheme(String code, String name, String plan, String option, String isin) {
        return """
                {"scheme_code":"%s","scheme_name":"%s","amc_name":"Demo Gamma Mutual Fund",
                 "category":"Open Ended Schemes(Equity Scheme - Flexi Cap Fund)","plan":"%s","option":"%s",
                 "isin_growth":"%s","isin_div_reinvest":null}""".formatted(code, name, plan, option, isin);
    }

    public static String navs(String code, String... rows) {
        return "{\"scheme_code\":\"" + code + "\",\"data\":[" + String.join(",", rows) + "]}";
    }

    public static String nav(String date, String value) {
        return "{\"date\":\"" + date + "\",\"nav\":" + value + "}";
    }

    public static String portfolio(int pages, int total, String... lines) {
        return """
                {"scheme_name":"Gamma Flexi Cap Fund","portfolio_date":"2026-11-01",
                 "published_at":"2026-12-09T10:00:00","data":[%s],
                 "pagination":{"page":1,"page_size":100,"total_items":%d,"total_pages":%d}}"""
                .formatted(String.join(",", lines), total, pages);
    }

    public static String line(String name, String isin, String type, String crore, String percent) {
        return """
                {"symbol":null,"company_name":"%s","isin":%s,"instrument_type":"%s","sector":null,
                 "industry":"Demo industry","quantity":1000,"market_value_cr":%s,"pct_of_aum":%s}"""
                .formatted(name, isin == null ? null : "\"" + isin + "\"", type, crore, percent);
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
