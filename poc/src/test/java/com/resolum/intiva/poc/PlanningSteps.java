package com.resolum.intiva.poc;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.After;
import io.cucumber.java.ParameterType;
import io.cucumber.java.es.*;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.jupiter.api.Assumptions;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.web.server.ResponseStatusException;

/** Steps de US 032, US 033, US 034, US 035 y TS 023. Los escenarios @db requieren INTIVA_TEST_DB. */
public class PlanningSteps {
    private static final String KEY = "local-test-service-secret-not-for-production";
    private static final String TOKEN = "owner";
    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules();

    private final LegacyClient legacy = mock(LegacyClient.class);
    private final GeminiPlanner model = mock(GeminiPlanner.class);
    private JdbcTemplate db = mock(JdbcTemplate.class);
    private AgentController agent;

    private AgentController.Suggestion suggestion;
    private AgentController.Insights insights;
    private ResponseStatusException rejected;

    // Estado de los escenarios con base de datos
    private HttpServer http;
    private FinancesController finance;
    private CommunicationsController consumer;
    private long owner;
    private AgentController.View view;
    private int noticesBefore;

    /** Montos con punto decimal, sin depender del locale (en es el punto sería separador de miles). */
    @ParameterType("-?[0-9]+(?:[.][0-9]+)?")
    public BigDecimal monto(String texto) {
        return new BigDecimal(texto);
    }

    @After
    public void stop() {
        if (http != null) http.stop(0);
    }

    // ---------- Comunes ----------

    @Dado("que la persona tiene las categorías de gasto {string} \\({int}) y {string} \\({int})")
    public void categorias(String a, int idA, String b, int idB) {
        var categories = List.of(new LegacyClient.Category(idA, a), new LegacyClient.Category(idB, b));
        when(legacy.owner(TOKEN)).thenReturn(1L);
        when(legacy.categories(1L, TOKEN)).thenReturn(categories);
        agent = new AgentController(db, legacy, model, "http://127.0.0.1:1", KEY);
        agent.configureExtras("http://127.0.0.1:1", "http://127.0.0.1:1");
    }

    // ---------- US 033 ----------

    @Dado("que el modelo clasifica el gasto como la categoría {int}")
    public void modeloClasifica(int id) {
        when(model.classify(anyString(), anyList())).thenReturn((long) id);
    }

    @Cuando("la persona pide una sugerencia para {string} por {monto} {word}")
    public void pideSugerencia(String descripcion, BigDecimal monto, String moneda) {
        try {
            suggestion = agent.suggest(TOKEN, new AgentController.SuggestionRequest(
                descripcion, monto, moneda));
        } catch (ResponseStatusException e) {
            rejected = e;
        }
    }

    @Entonces("la respuesta tiene estado {string} y la categoría {string}")
    public void sugerida(String estado, String etiqueta) {
        assertEquals(estado, suggestion.status());
        assertEquals(etiqueta, suggestion.label());
    }

    @Entonces("la respuesta tiene estado {string} y no incluye categoría")
    public void noDisponible(String estado) {
        assertEquals(estado, suggestion.status());
        assertNull(suggestion.categoryId());
    }

    @Entonces("no se guarda ningún dato hasta que la persona confirme")
    public void nadaGuardado() {
        verifyNoInteractions(db);
    }

    @Entonces("se rechaza la solicitud con el código {int}")
    public void solicitudRechazada(int codigo) {
        assertNotNull(rejected, "Se esperaba un rechazo");
        assertEquals(codigo, rejected.getStatusCode().value());
    }

    // ---------- US 034 ----------

    @Dado("los gastos personales de {word}:")
    public void gastos(String mes, DataTable tabla) throws Exception {
        var rows = new StringBuilder("[");
        for (var fila : tabla.asMaps()) {
            if (rows.length() > 1) rows.append(',');
            rows.append("{\"month\":\"").append(mes).append("\",\"categoryId\":").append(fila.get("categoria"))
                .append(",\"amount\":").append(fila.get("monto")).append('}');
        }
        when(legacy.get("/api/v1/personal-expenses", TOKEN)).thenReturn(json.readTree(rows.append(']').toString()));
    }

    @Dado("no tiene gastos registrados")
    public void sinGastos() throws Exception {
        when(legacy.get("/api/v1/personal-expenses", TOKEN)).thenReturn(json.readTree("[]"));
    }

    @Cuando("la persona consulta el resumen financiero de {string}")
    public void consultaResumen(String mes) {
        try {
            insights = agent.insights(TOKEN, mes);
        } catch (ResponseStatusException e) {
            rejected = e;
        }
    }

    @Entonces("se cuentan {int} gastos hormiga por un total de {monto}")
    public void hormiga(int cantidad, BigDecimal total) {
        assertEquals(cantidad, insights.smallExpenseCount());
        assertEquals(0, total.compareTo(insights.smallExpenseTotal()));
    }

    @Entonces("la categoría con mayor total es {string} con {monto}")
    public void mayorCategoria(String etiqueta, BigDecimal total) {
        var primera = insights.categories().getFirst();
        assertEquals(etiqueta, primera.label());
        assertEquals(0, total.compareTo(primera.total()));
    }

    @Entonces("se rechaza la consulta con el código {int}")
    public void consultaRechazada(int codigo) {
        solicitudRechazada(codigo);
    }

    // ---------- US 032 / US 035 / TS 023 (con base de datos) ----------

    @Dado("un entorno con base de datos de prueba")
    public void entornoConBase() throws Exception {
        var url = System.getenv("INTIVA_TEST_DB");
        Assumptions.assumeTrue(url != null && !url.isBlank(), "INTIVA_TEST_DB no está definida");
        var ds = new DriverManagerDataSource(url, System.getenv().getOrDefault("INTIVA_TEST_DB_USER", "intiva_test"),
            System.getenv().getOrDefault("INTIVA_TEST_DB_PASSWORD", ""));
        new ResourceDatabasePopulator(new ClassPathResource("agent.sql"), new ClassPathResource("finances.sql"),
            new ClassPathResource("communications.sql"), new ClassPathResource("savings.sql")).execute(ds);
        db = new JdbcTemplate(ds);
        finance = new FinancesController(db, json, KEY);
        owner = System.nanoTime();
        when(legacy.owner("owner")).thenReturn(owner);
        when(legacy.owner("other")).thenReturn(owner + 1);
        http = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        http.createContext("/internal/plan-limits", exchange -> {
            try {
                byte[] result;
                if (exchange.getRequestMethod().equals("GET")) result = "{}".getBytes(StandardCharsets.UTF_8);
                else {
                    var cmd = json.readValue(exchange.getRequestBody(), PlanLimit.class);
                    result = json.writeValueAsBytes(
                        finance.apply(exchange.getRequestHeaders().getFirst("X-Intiva-Service-Key"), cmd));
                }
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, result.length);
                exchange.getResponseBody().write(result);
            } catch (Exception e) {
                exchange.sendResponseHeaders(500, -1);
            } finally {
                exchange.close();
            }
        });
        http.start();
        var base = "http://127.0.0.1:" + http.getAddress().getPort();
        agent = new AgentController(db, legacy, model, base, KEY);
        agent.configureExtras(base, base);
        consumer = new CommunicationsController(db, json, legacy);
    }

    @Dado("una persona con gastos de {monto} en la categoría {string} \\({int}) en {word}")
    public void personaConGastos(BigDecimal monto, String etiqueta, int id, String mes) throws Exception {
        when(legacy.get("/api/v1/personal-expenses", "owner")).thenReturn(json.readTree(
            "[{\"month\":\"" + mes + "\",\"categoryId\":" + id + ",\"amount\":" + monto + "}]"));
        when(legacy.categories(owner, "owner")).thenReturn(List.of(new LegacyClient.Category(id, etiqueta)));
    }

    @Dado("que Gemini propone un límite de {monto} para la categoría {int}")
    public void geminiPropone(BigDecimal limite, int id) {
        when(model.propose(anyList())).thenReturn(new GeminiPlanner.Advice(id, limite, "Revisa el límite"));
    }

    @Cuando("la persona genera el plan de {string}")
    public void generaPlan(String mes) {
        view = agent.generate("owner", new AgentController.Generate(mes));
    }

    @Dado("un plan generado para {string}")
    public void planGenerado(String mes) {
        generaPlan(mes);
    }

    @Entonces("el plan queda en estado {string}")
    public void estadoPlan(String estado) {
        assertEquals(estado, view.status());
    }

    @Entonces("no existe ningún límite mensual guardado")
    public void sinLimites() {
        assertEquals(0, db.queryForObject("select count(*) from monthly_limits where owner_id=?", Integer.class, owner));
    }

    @Cuando("la persona edita el límite a {monto}")
    public void editaLimite(BigDecimal limite) {
        view = agent.edit("owner", view.id(), new AgentController.Update(view.version(), limite));
    }

    @Dado("el límite editado a {monto}")
    public void limiteEditado(BigDecimal limite) {
        editaLimite(limite);
    }

    @Entonces("el plan está en la versión {int}")
    public void version(int version) {
        assertEquals(version, view.version());
    }

    @Entonces("aprobar la versión {int} se rechaza")
    public void aprobarObsoleta(int version) {
        assertThrows(ResponseStatusException.class,
            () -> agent.approve("owner", view.id(), new AgentController.Approval(version)));
    }

    @Cuando("la persona aprueba la versión {int} dos veces")
    public void apruebaDosVeces(int version) {
        view = agent.approve("owner", view.id(), new AgentController.Approval(version));
        view = agent.approve("owner", view.id(), new AgentController.Approval(version));
    }

    @Dado("la versión {int} aprobada")
    public void versionAprobada(int version) {
        view = agent.approve("owner", view.id(), new AgentController.Approval(version));
        assertEquals("ACTIVE", view.status());
    }

    @Entonces("existe un solo límite mensual de {monto}")
    public void unSoloLimite(BigDecimal monto) {
        assertEquals(1, db.queryForObject("select count(*) from monthly_limits where owner_id=?", Integer.class, owner));
        assertEquals(0, monto.compareTo(db.queryForObject(
            "select amount from monthly_limits where owner_id=?", BigDecimal.class, owner)));
    }

    @Entonces("la persona recibe un solo aviso de plan aplicado")
    public void unAvisoAplicado() throws Exception {
        var payload = db.queryForObject("select payload from limit_outbox where plan_id=?", String.class, view.id());
        var message = MessageBuilder.withBody(payload.getBytes(StandardCharsets.UTF_8)).build();
        consumer.consume(message);
        consumer.consume(message);
        assertEquals(1, consumer.list("owner").size());
    }

    @Cuando("se registra dos veces un gasto de {monto} en la categoría {int}")
    public void registraGasto(BigDecimal monto, int id) throws Exception {
        noticesBefore = consumer.list("owner").size();
        var expense = new FinancesController.Expense(owner, owner, "2026-12", id, monto);
        finance.track(KEY, expense);
        finance.track(KEY, expense);
    }

    @Entonces("se guarda un solo gasto seguido")
    public void unGastoSeguido() {
        assertEquals(1, db.queryForObject("select count(*) from tracked_expenses where owner_id=?", Integer.class, owner));
    }

    @Entonces("la persona recibe un solo aviso de límite alcanzado")
    public void unAvisoLimite() throws Exception {
        var alert = db.queryForObject("select payload from budget_alert_outbox where payload like ?",
            String.class, "%" + view.id() + "%");
        var message = MessageBuilder.withBody(alert.getBytes(StandardCharsets.UTF_8)).build();
        consumer.consume(message);
        consumer.consume(message);
        assertEquals(noticesBefore + 1, consumer.list("owner").size());
    }

    @Entonces("otra persona no puede consultar el plan")
    public void otraPersona() {
        assertThrows(ResponseStatusException.class, () -> agent.get("other", view.id()));
    }
}
