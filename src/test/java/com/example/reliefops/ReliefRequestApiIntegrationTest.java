package com.example.reliefops;

import com.example.reliefops.requests.ReliefRequest;
import com.example.reliefops.requests.RequestStatus;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.RollbackException;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.UUID;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class ReliefRequestApiIntegrationTest {
    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EntityManagerFactory entityManagers;

    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final JsonMapper json = JsonMapper.builder().build();

    @BeforeEach
    void clearRequests() {
        jdbc.update("DELETE FROM relief_requests");
        jdbc.update("DELETE FROM incidents");
    }

    @Test
    void servesTheFrontendAndItsAssetsFromTheApplication() throws Exception {
        HttpResponse<String> homepage = send("GET", "/", null);
        assertThat(homepage.statusCode()).isEqualTo(200);
        assertThat(homepage.headers().firstValue("Content-Type").orElse("")).contains("text/html");
        assertThat(homepage.body()).contains("Relief requests", "src=\"/app.js\"", "href=\"/styles.css\"");
        for (String asset : new String[]{"/app.js", "/styles.css", "/favicon.svg"}) {
            HttpResponse<String> response = send("GET", asset, null);
            assertThat(response.statusCode()).as(asset).isEqualTo(200);
            assertThat(response.body()).isNotBlank();
        }
    }

    @Test
    void exposesOpenApiAndSwaggerUiForBothModules() throws Exception {
        HttpResponse<String> response = send("GET", "/v3/api-docs", null);
        assertThat(response.statusCode()).isEqualTo(200);
        JsonNode spec = json.readTree(response.body());
        assertThat(spec.at("/info/title").asString()).isEqualTo("ReliefOps API");
        JsonNode paths = spec.get("paths");
        assertThat(paths.size()).isEqualTo(5);
        for (String path : new String[]{"/api/incidents", "/api/incidents/{id}", "/api/requests", "/api/requests/{id}"}) {
            assertThat(paths.get(path).get("get").at("/responses/200/content/application~1json/schema").isMissingNode())
                    .as("GET %s success schema", path).isFalse();
        }
        assertThat(paths.get("/api/requests/{id}/status").get("patch").at("/responses/200").isMissingNode()).isFalse();
        assertThat(paths.get("/api/incidents").get("post").at("/responses/201").isMissingNode()).isFalse();
        assertThat(paths.get("/api/incidents/{id}").get("get").isMissingNode()).isFalse();
        assertThat(paths.get("/api/requests").get("get").isMissingNode()).isFalse();
        assertThat(paths.get("/api/requests").get("post").at("/responses/201").isMissingNode()).isFalse();
        assertThat(paths.get("/api/requests/{id}").get("get").isMissingNode()).isFalse();
        assertThat(paths.get("/api/requests/{id}/status").get("patch").at("/responses/409").isMissingNode()).isFalse();
        JsonNode input = spec.at("/components/schemas/CreateReliefRequest");
        assertThat(input.get("required").toString()).contains("description", "location", "urgency").doesNotContain("incidentId");
        assertThat(input.at("/properties/description/maxLength").asInt()).isEqualTo(2000);
        assertThat(send("GET", "/v3/api-docs.yaml", null).statusCode()).isEqualTo(200);
        assertThat(send("GET", "/swagger-ui.html", null).statusCode()).isEqualTo(302);
        assertThat(send("GET", "/swagger-ui/index.html", null).body()).contains("Swagger UI");
        assertThat(send("GET", "/v3/api-docs/swagger-config", null).body()).contains("/v3/api-docs");
    }

    @Test
    void createsPersistsAndRetrievesARequestOverHttp() throws Exception {
        HttpResponse<String> created = create("Water", "HIGH");
        assertThat(created.statusCode()).isEqualTo(201);
        JsonNode body = json.readTree(created.body());
        String id = body.get("id").asString();
        assertThat(body.get("status").asString()).isEqualTo("OPEN");
        assertThat(body.get("createdAt").asString()).isNotBlank();
        assertThat(body.get("incidentId").isNull()).isTrue();
        assertThat(created.headers().firstValue("Location")).contains(base() + "/api/requests/" + id);
        assertThat(jdbc.queryForObject("SELECT description FROM relief_requests WHERE id = ?",
                String.class, UUID.fromString(id))).isEqualTo("Water");

        HttpResponse<String> retrieved = send("GET", "/api/requests/" + id, null);
        assertThat(retrieved.statusCode()).isEqualTo(200);
        assertThat(json.readTree(retrieved.body()).get("id").asString()).isEqualTo(id);
    }

    @Test
    void listsNewestFirstWithPaginationAndStatusFiltering() throws Exception {
        create("Water", "HIGH");
        String id = json.readTree(create("Shelter", "CRITICAL").body()).get("id").asString();
        assertThat(send("PATCH", "/api/requests/" + id + "/status", "{\"status\":\"IN_PROGRESS\"}")
                .statusCode()).isEqualTo(200);

        HttpResponse<String> firstPage = send("GET", "/api/requests?size=1", null);
        assertThat(firstPage.statusCode()).isEqualTo(200);
        JsonNode page = json.readTree(firstPage.body());
        assertThat(page.get("totalElements").asInt()).isEqualTo(2);
        assertThat(page.get("totalPages").asInt()).isEqualTo(2);
        assertThat(page.get("content").get(0).get("id").asString()).isEqualTo(id);

        JsonNode secondPage = json.readTree(send("GET", "/api/requests?page=1&size=1", null).body());
        assertThat(secondPage.get("content").get(0).get("description").asString()).isEqualTo("Water");

        JsonNode filtered = json.readTree(send("GET", "/api/requests?status=OPEN", null).body());
        assertThat(filtered.get("totalElements").asInt()).isEqualTo(1);
        assertThat(filtered.get("content").get(0).get("description").asString()).isEqualTo("Water");
    }

    @Test
    void completesLifecycleAndRejectsReopeningWithoutChangingPersistedState() throws Exception {
        String id = json.readTree(create("Water", "HIGH").body()).get("id").asString();
        String path = "/api/requests/" + id + "/status";
        assertThat(send("PATCH", path, "{\"status\":\"IN_PROGRESS\"}").statusCode()).isEqualTo(200);
        assertThat(send("PATCH", path, "{\"status\":\"FULFILLED\"}").statusCode()).isEqualTo(200);

        HttpResponse<String> repeated = send("PATCH", path, "{\"status\":\"FULFILLED\"}");
        assertThat(repeated.statusCode()).isEqualTo(200);
        HttpResponse<String> rejected = send("PATCH", path, "{\"status\":\"OPEN\"}");
        assertThat(rejected.statusCode()).isEqualTo(409);
        assertThat(json.readTree(rejected.body()).get("status").asInt()).isEqualTo(409);
        assertThat(jdbc.queryForObject("SELECT status FROM relief_requests WHERE id = ?",
                String.class, UUID.fromString(id))).isEqualTo("FULFILLED");
    }

    @Test
    void invalidInputDoesNotPersistAndUnknownIdsReturn404() throws Exception {
        HttpResponse<String> invalid = send("POST", "/api/requests",
                "{\"description\":\"\",\"location\":\"Hatay\",\"urgency\":\"HIGH\"}");
        assertThat(invalid.statusCode()).isEqualTo(400);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM relief_requests", Long.class)).isZero();
        String missing = "/api/requests/" + UUID.randomUUID();
        assertThat(send("GET", missing, null).statusCode()).isEqualTo(404);
        assertThat(send("PATCH", missing + "/status", "{\"status\":\"CANCELLED\"}")
                .statusCode()).isEqualTo(404);
    }

    @Test
    void databaseRejectsInvalidStatusEvenOutsideTheApi() throws Exception {
        UUID id = UUID.fromString(json.readTree(create("Water", "HIGH").body()).get("id").asString());

        assertThatThrownBy(() -> jdbc.update("UPDATE relief_requests SET status = 'UNKNOWN' WHERE id = ?", id))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void optimisticLockingPreventsOverlappingUpdatesFromOverwritingEachOther() throws Exception {
        UUID id = UUID.fromString(json.readTree(create("Water", "HIGH").body()).get("id").asString());
        try (var first = entityManagers.createEntityManager(); var second = entityManagers.createEntityManager()) {
            first.getTransaction().begin();
            second.getTransaction().begin();
            ReliefRequest firstCopy = first.find(ReliefRequest.class, id);
            ReliefRequest staleCopy = second.find(ReliefRequest.class, id);
            firstCopy.transitionTo(RequestStatus.IN_PROGRESS);
            first.getTransaction().commit();

            staleCopy.transitionTo(RequestStatus.CANCELLED);
            assertThatThrownBy(() -> second.getTransaction().commit()).isInstanceOf(RollbackException.class);
        }
        assertThat(jdbc.queryForObject("SELECT status FROM relief_requests WHERE id = ?", String.class, id))
                .isEqualTo("IN_PROGRESS");
    }

    @Test
    void createsRetrievesAndPaginatesIncidents() throws Exception {
        HttpResponse<String> created = createIncident("  Flood response  ", "  Hatay  ");
        assertThat(created.statusCode()).isEqualTo(201);
        JsonNode incident = json.readTree(created.body());
        String id = incident.get("id").asString();
        assertThat(incident.get("title").asString()).isEqualTo("Flood response");
        assertThat(incident.get("location").asString()).isEqualTo("Hatay");
        assertThat(incident.get("createdAt").asString()).isNotBlank();
        assertThat(created.headers().firstValue("Location")).contains(base() + "/api/incidents/" + id);
        assertThat(jdbc.queryForObject("SELECT title FROM incidents WHERE id = ?", String.class,
                UUID.fromString(id))).isEqualTo("Flood response");
        HttpResponse<String> retrieved = send("GET", "/api/incidents/" + id, null);
        assertThat(retrieved.statusCode()).isEqualTo(200);
        assertThat(json.readTree(retrieved.body()).get("id").asString()).isEqualTo(id);

        JsonNode newer = json.readTree(createIncident("Winter response", "Malatya").body());
        HttpResponse<String> listed = send("GET", "/api/incidents?size=1", null);
        assertThat(listed.statusCode()).isEqualTo(200);
        JsonNode page = json.readTree(listed.body());
        assertThat(page.get("totalElements").asInt()).isEqualTo(2);
        assertThat(page.get("totalPages").asInt()).isEqualTo(2);
        assertThat(page.get("content").get(0).get("id").asString()).isEqualTo(newer.get("id").asString());
        JsonNode secondPage = json.readTree(send("GET", "/api/incidents?page=1&size=1", null).body());
        assertThat(secondPage.get("content").get(0).get("id").asString()).isEqualTo(id);
    }

    @Test
    void groupsRequestsAndCombinesIncidentAndStatusFilters() throws Exception {
        UUID first = UUID.fromString(json.readTree(createIncident("Flood", "Hatay").body()).get("id").asString());
        UUID second = UUID.fromString(json.readTree(createIncident("Winter", "Malatya").body()).get("id").asString());
        HttpResponse<String> created = createForIncident("Water", first);
        assertThat(created.statusCode()).isEqualTo(201);
        JsonNode water = json.readTree(created.body());
        assertThat(water.get("incidentId").asString()).isEqualTo(first.toString());
        assertThat(jdbc.queryForObject("SELECT incident_id FROM relief_requests WHERE id = ?", UUID.class,
                UUID.fromString(water.get("id").asString()))).isEqualTo(first);
        assertThat(createForIncident("Shelter", first).statusCode()).isEqualTo(201);
        assertThat(createForIncident("Blankets", second).statusCode()).isEqualTo(201);
        assertThat(create("Ungrouped need", "LOW").statusCode()).isEqualTo(201);
        assertThat(send("PATCH", "/api/requests/" + water.get("id").asString() + "/status",
                "{\"status\":\"IN_PROGRESS\"}").statusCode()).isEqualTo(200);

        JsonNode firstPage = json.readTree(send("GET", "/api/requests?incidentId=" + first + "&size=1", null).body());
        assertThat(firstPage.get("totalElements").asInt()).isEqualTo(2);
        assertThat(firstPage.get("totalPages").asInt()).isEqualTo(2);
        assertThat(firstPage.get("content").get(0).get("incidentId").asString()).isEqualTo(first.toString());
        JsonNode next = json.readTree(send("GET", "/api/requests?incidentId=" + first + "&size=1&page=1", null).body());
        assertThat(next.get("content").get(0).get("id").asString())
                .isNotEqualTo(firstPage.get("content").get(0).get("id").asString());
        JsonNode combined = json.readTree(send("GET", "/api/requests?incidentId=" + first + "&status=IN_PROGRESS", null).body());
        assertThat(combined.get("totalElements").asInt()).isEqualTo(1);
        assertThat(combined.get("content").get(0).get("description").asString()).isEqualTo("Water");
        assertThat(json.readTree(send("GET", "/api/requests?incidentId=" + first + "&status=FULFILLED", null).body())
                .get("totalElements").asInt()).isZero();
        assertThat(json.readTree(send("GET", "/api/requests?status=OPEN", null).body()).get("totalElements").asInt()).isEqualTo(3);
        assertThat(json.readTree(send("GET", "/api/requests", null).body()).get("totalElements").asInt()).isEqualTo(4);
        JsonNode other = json.readTree(send("GET", "/api/requests?incidentId=" + second, null).body());
        assertThat(other.get("totalElements").asInt()).isEqualTo(1);
        assertThat(other.get("content").get(0).get("description").asString()).isEqualTo("Blankets");
    }

    @Test
    void searchesAcrossPagesAndCombinesAllFilters() throws Exception {
        String first = json.readTree(createIncident("Flood", "Bafra").body()).get("id").asString();
        String second = json.readTree(createIncident("Shelter", "Antakya").body()).get("id").asString();
        String water = json.readTree(send("POST", "/api/requests", json.writeValueAsString(Map.of(
                "description", "Water for 40 households", "location", "Bafra, Samsun", "urgency", "HIGH", "incidentId", first))).body()).get("id").asString();
        String critical = json.readTree(send("POST", "/api/requests", json.writeValueAsString(Map.of(
                "description", "Water delivery kits", "location", "Bafra, Samsun", "urgency", "CRITICAL", "incidentId", first))).body()).get("id").asString();
        send("POST", "/api/requests", json.writeValueAsString(Map.of(
                "description", "Winter blankets", "location", "Erzurum", "urgency", "LOW", "incidentId", first)));
        send("POST", "/api/requests", json.writeValueAsString(Map.of(
                "description", "Water containers", "location", "Antakya", "urgency", "HIGH", "incidentId", second)));
        assertThat(send("PATCH", "/api/requests/" + critical + "/status", "{\"status\":\"IN_PROGRESS\"}").statusCode()).isEqualTo(200);

        JsonNode page = json.readTree(send("GET", "/api/requests?q=WaTeR&size=1", null).body());
        assertThat(page.get("totalElements").asInt()).isEqualTo(3);
        assertThat(page.get("totalPages").asInt()).isEqualTo(3);
        JsonNode next = json.readTree(send("GET", "/api/requests?q=water&size=1&page=1", null).body());
        assertThat(next.at("/content/0/id").asString()).isNotEqualTo(page.at("/content/0/id").asString());
        JsonNode combined = json.readTree(send("GET", "/api/requests?q=%20WATER%20&incidentId=" + first
                + "&urgency=CRITICAL&status=IN_PROGRESS", null).body());
        assertThat(combined.get("totalElements").asInt()).isEqualTo(1);
        assertThat(combined.at("/content/0/id").asString()).isEqualTo(critical);
        JsonNode location = json.readTree(send("GET", "/api/requests?q=erzurum", null).body());
        assertThat(location.get("totalElements").asInt()).isEqualTo(1);
        assertThat(location.at("/content/0/description").asString()).isEqualTo("Winter blankets");
        JsonNode high = json.readTree(send("GET", "/api/requests?urgency=HIGH&incidentId=" + first, null).body());
        assertThat(high.get("totalElements").asInt()).isEqualTo(1);
        assertThat(high.at("/content/0/id").asString()).isEqualTo(water);
        assertThat(json.readTree(send("GET", "/api/requests?q=%20%20", null).body()).get("totalElements").asInt()).isEqualTo(4);
    }

    @ParameterizedTest
    @ValueSource(strings = {"%", "_", "\\", "' OR 1=1 --"})
    void searchesPunctuationAsLiteralText(String term) throws Exception {
        assertThat(create("Need " + term + " supplies", "MEDIUM").statusCode()).isEqualTo(201);
        create("Ordinary supplies", "MEDIUM");
        JsonNode page = json.readTree(send("GET", "/api/requests?q=" + URLEncoder.encode(term, StandardCharsets.UTF_8), null).body());
        assertThat(page.get("totalElements").asInt()).isEqualTo(1);
        assertThat(page.at("/content/0/description").asString()).isEqualTo("Need " + term + " supplies");
    }

    @Test
    void searchesTurkishPlaceNamesWithConsistentDatabaseCaseConversion() throws Exception {
        assertThat(create("Drinking water in İzmir", "HIGH").statusCode()).isEqualTo(201);
        for (String term : new String[]{"izmir", "İZMİR"}) {
            JsonNode page = json.readTree(send("GET", "/api/requests?q=" + URLEncoder.encode(term, StandardCharsets.UTF_8), null).body());
            assertThat(page.get("totalElements").asInt()).as(term).isEqualTo(1);
        }
    }

    @Test
    void rejectsOverlongSearchText() throws Exception {
        HttpResponse<String> response = send("GET", "/api/requests?q=" + "x".repeat(201), null);
        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(json.readTree(response.body()).get("status").asInt()).isEqualTo(400);
    }

    @Test
    void rejectsMissingIncidentsWithoutPersistingARequest() throws Exception {
        UUID missing = UUID.randomUUID();
        assertThat(send("GET", "/api/incidents/" + missing, null).statusCode()).isEqualTo(404);
        assertThat(send("GET", "/api/requests?incidentId=" + missing, null).statusCode()).isEqualTo(404);
        HttpResponse<String> rejected = createForIncident("Water", missing);
        assertThat(rejected.statusCode()).isEqualTo(404);
        assertThat(json.readTree(rejected.body()).get("detail").asString()).contains(missing.toString());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM relief_requests", Long.class)).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"title\":\"\",\"location\":\"Hatay\"}", "{\"title\":\"Flood\",\"location\":\" \"}"})
    void validatesIncidentInput(String body) throws Exception {
        HttpResponse<String> response = send("POST", "/api/incidents", body);
        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(json.readTree(response.body()).has("errors")).isTrue();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM incidents", Long.class)).isZero();
    }

    @Test
    void rejectsOversizedIncidentFields() throws Exception {
        assertThat(createIncident("x".repeat(201), "Hatay").statusCode()).isEqualTo(400);
        assertThat(createIncident("Flood", "x".repeat(256)).statusCode()).isEqualTo(400);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/incidents?page=-1", "/api/incidents?size=0", "/api/incidents?size=101", "/api/incidents/not-a-uuid"})
    void rejectsInvalidIncidentQueries(String path) throws Exception {
        assertThat(send("GET", path, null).statusCode()).isEqualTo(400);
    }

    @Test
    void foreignKeyRejectsMissingIncidentsAndProtectsReferencedIncidents() throws Exception {
        UUID id = UUID.fromString(json.readTree(create("Water", "HIGH").body()).get("id").asString());
        assertThatThrownBy(() -> jdbc.update("UPDATE relief_requests SET incident_id = ? WHERE id = ?", UUID.randomUUID(), id))
                .isInstanceOf(DataIntegrityViolationException.class);
        UUID incident = UUID.fromString(json.readTree(createIncident("Flood", "Hatay").body()).get("id").asString());
        jdbc.update("UPDATE relief_requests SET incident_id = ? WHERE id = ?", incident, id);
        assertThatThrownBy(() -> jdbc.update("DELETE FROM incidents WHERE id = ?", incident))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(jdbc.queryForObject("SELECT incident_id FROM relief_requests WHERE id = ?", UUID.class, id))
                .isEqualTo(incident);
    }

    @Test
    void migrationPreservesRequestsCreatedBeforeIncidentsExisted() {
        String schema = "upgrade_test";
        Flyway.configure().dataSource(jdbc.getDataSource()).schemas(schema).defaultSchema(schema)
                .target("1").load().migrate();
        UUID legacy = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO upgrade_test.relief_requests
                    (id, description, location, urgency, status, created_at, updated_at, version)
                VALUES (?, 'Existing need', 'Hatay', 'HIGH', 'OPEN', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)
                """, legacy);

        Flyway.configure().dataSource(jdbc.getDataSource()).schemas(schema).defaultSchema(schema).load().migrate();

        assertThat(jdbc.queryForObject("SELECT description FROM upgrade_test.relief_requests WHERE id = ?", String.class, legacy))
                .isEqualTo("Existing need");
        assertThat(jdbc.queryForObject("SELECT incident_id FROM upgrade_test.relief_requests WHERE id = ?", UUID.class, legacy))
                .isNull();
    }

    private HttpResponse<String> createIncident(String title, String location) throws Exception {
        return send("POST", "/api/incidents", json.writeValueAsString(Map.of("title", title, "location", location)));
    }

    private HttpResponse<String> createForIncident(String description, UUID incidentId) throws Exception {
        return send("POST", "/api/requests", json.writeValueAsString(Map.of(
                "description", description, "location", "Hatay", "urgency", "HIGH", "incidentId", incidentId.toString())));
    }

    private HttpResponse<String> create(String description, String urgency) throws Exception {
        return send("POST", "/api/requests", json.writeValueAsString(Map.of(
                "description", description, "location", "Hatay", "urgency", urgency)));
    }

    private HttpResponse<String> send(String method, String path, String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(base() + path))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body)).build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private String base() {
        return "http://localhost:" + port;
    }
}
