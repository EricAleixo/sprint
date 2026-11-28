package org.aleixo.spring;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Fala com a API do start.spring.io (a mesma usada pelo site e pelos IDEs). */
public final class InitializrClient {
    private static final String BASE = "https://start.spring.io";
    private static final String USER_AGENT = "sprint-cli/1.0";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    public Metadata metadata() throws IOException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(BASE))
                .header("Accept", "application/vnd.initializr.v2.3+json")
                .header("User-Agent", USER_AGENT)
                .timeout(Duration.ofSeconds(20))
                .GET()
                .build();
        HttpResponse<byte[]> response = send(request);
        if (response.statusCode() != 200) {
            throw new IOException("start.spring.io respondeu HTTP " + response.statusCode());
        }
        JsonNode root = MAPPER.readTree(response.body());

        List<Metadata.Dependency> deps = new ArrayList<>();
        for (JsonNode group : root.path("dependencies").path("values")) {
            String groupName = group.path("name").asText();
            for (JsonNode d : group.path("values")) {
                deps.add(new Metadata.Dependency(
                        d.path("id").asText(),
                        d.path("name").asText(),
                        d.path("description").asText(""),
                        groupName));
            }
        }
        List<Metadata.Choice> types = choices(root.path("type"));
        types.removeIf(c -> !c.id().endsWith("-project"));

        return new Metadata(
                types,
                choices(root.path("language")),
                choices(root.path("javaVersion")),
                choices(root.path("bootVersion")),
                choices(root.path("packaging")),
                root.path("javaVersion").path("default").asText("17"),
                root.path("bootVersion").path("default").asText(),
                deps);
    }

    /** Baixa o projeto pronto (zip). */
    public byte[] generate(ProjectSpec spec) throws IOException {
        Map<String, String> q = new LinkedHashMap<>();
        q.put("type", spec.type());
        q.put("language", spec.language());
        q.put("bootVersion", spec.bootVersion());
        q.put("javaVersion", spec.javaVersion());
        q.put("packaging", spec.packaging());
        q.put("groupId", spec.group());
        q.put("artifactId", spec.name());
        q.put("name", spec.name());
        if (!spec.dependencies().isEmpty()) {
            q.put("dependencies", String.join(",", spec.dependencies()));
        }
        StringBuilder url = new StringBuilder(BASE).append("/starter.zip?");
        q.forEach((k, v) -> url.append(k).append('=').append(URLEncoder.encode(v, StandardCharsets.UTF_8)).append('&'));

        HttpRequest request = HttpRequest.newBuilder(URI.create(url.toString()))
                .header("User-Agent", USER_AGENT)
                .timeout(Duration.ofSeconds(60))
                .GET()
                .build();
        HttpResponse<byte[]> response = send(request);
        if (response.statusCode() != 200) {
            String body = new String(response.body(), StandardCharsets.UTF_8);
            String message = body;
            try {
                message = MAPPER.readTree(body).path("message").asText(body);
            } catch (IOException ignored) {
                // corpo não era JSON; usa o texto cru
            }
            throw new IOException("start.spring.io recusou o pedido: " + message);
        }
        return response.body();
    }

    private HttpResponse<byte[]> send(HttpRequest request) throws IOException {
        try {
            return http.send(request, HttpResponse.BodyHandlers.ofByteArray());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("interrompido", e);
        }
    }

    private static List<Metadata.Choice> choices(JsonNode node) {
        List<Metadata.Choice> list = new ArrayList<>();
        for (JsonNode v : node.path("values")) {
            String id = v.path("id").asText();
            list.add(new Metadata.Choice(id, v.path("name").asText(id)));
        }
        return list;
    }
}
