package br.ufpa.dsai.estilomarcado.regressao;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.PostgreSQLContainer;

import com.jayway.jsonpath.JsonPath;

import br.ufpa.dsai.estilomarcado.autenticacao.model.EstadoConta;
import br.ufpa.dsai.estilomarcado.autenticacao.model.PerfilUsuario;
import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;
import br.ufpa.dsai.estilomarcado.autenticacao.repository.UsuarioRepository;
import br.ufpa.dsai.estilomarcado.autenticacao.security.UsuarioPrincipal;
import br.ufpa.dsai.estilomarcado.catalogo.model.Profissional;
import br.ufpa.dsai.estilomarcado.catalogo.model.Servico;
import br.ufpa.dsai.estilomarcado.catalogo.model.Unidade;
import br.ufpa.dsai.estilomarcado.catalogo.repository.ProfissionalRepository;
import br.ufpa.dsai.estilomarcado.catalogo.repository.ServicoRepository;
import br.ufpa.dsai.estilomarcado.catalogo.repository.UnidadeRepository;

/**
 * Base dos testes de regressao do nucleo de agenda. Sobe um PostgreSQL com as
 * migrations reais, compartilhado por todas as subclasses (o contexto do
 * Spring e o mesmo), fixa o relogio e monta filiais com equipe, servico,
 * jornada e contas de cada perfil. As requisicoes passam pela cadeia de
 * seguranca real com o mesmo principal que a sessao grava. Herda as
 * asserções do JUnit para as subclasses.
 */
@SpringBootTest(properties = "app.mcp.service-key=" + CenarioDeAgenda.CHAVE_MCP)
@AutoConfigureMockMvc
@Import(CenarioDeAgenda.RelogioFixo.class)
abstract class CenarioDeAgenda extends Assertions {

    /** Chave que o servidor MCP envia em {@code X-MCP-Service-Key}. */
    static final String CHAVE_MCP = "chave-mcp-da-regressao";

    /** Quinta, 01/10/2026, 09:00 em Sao Paulo. */
    static final Instant AGORA = Instant.parse("2026-10-01T12:00:00Z");
    static final LocalDate HOJE = LocalDate.of(2026, 10, 1);
    static final LocalDate SEGUNDA = LocalDate.of(2026, 10, 5);

    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    static {
        POSTGRES.start();
    }

    @TestConfiguration
    static class RelogioFixo {
        @Bean
        @Primary
        Clock relogioDaRegressao() {
            return Clock.fixed(AGORA, ZoneOffset.UTC);
        }
    }

    private static final AtomicInteger SEQUENCIA = new AtomicInteger();

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired UnidadeRepository unidades;
    @Autowired ProfissionalRepository profissionais;
    @Autowired ServicoRepository servicos;
    @Autowired UsuarioRepository usuarios;

    /** Filial pronta para agendar: dois profissionais, um corte e uma conta por perfil interno. */
    record Equipe(Unidade unidade, Profissional ana, Profissional bruno, Servico corte,
                  Usuario admin, Usuario recepcao, Usuario contaAna) {
    }

    @BeforeEach
    void limparBanco() {
        jdbc.execute("TRUNCATE TABLE estabelecimento, unidade, usuario, cliente RESTART IDENTITY CASCADE");
    }

    /**
     * Cria a filial com Ana e Bruno trabalhando de segunda a sabado, 09:00-12:00
     * e 14:00-18:00, e o servico Corte (30 min, R$ 50,00, sem intervalo) para os dois.
     */
    Equipe equipe(String nome) {
        Unidade unidade = unidades.save(new Unidade(nome));
        Profissional ana = profissionais.save(new Profissional("Ana " + nome, unidade));
        Profissional bruno = profissionais.save(new Profissional("Bruno " + nome, unidade));
        for (Profissional profissional : new Profissional[] {ana, bruno}) {
            for (int dia = 1; dia <= 6; dia++) {
                jornada(profissional, dia, "09:00", "12:00");
                jornada(profissional, dia, "14:00", "18:00");
            }
        }
        Servico corte = servico(unidade, "Corte", 30, 0, ana, bruno);
        return new Equipe(unidade, ana, bruno, corte,
                conta(PerfilUsuario.ADMINISTRADOR, unidade, null),
                conta(PerfilUsuario.RECEPCAO, unidade, null),
                conta(PerfilUsuario.PROFISSIONAL, unidade, ana));
    }

    Servico servico(Unidade unidade, String nome, int duracao, int intervalo, Profissional... habilitados) {
        Servico servico = new Servico(unidade, nome, duracao, new BigDecimal("50.00"));
        servico.setIntervaloMinutos(intervalo);
        servico.substituirProfissionais(Set.of(habilitados));
        return servicos.saveAndFlush(servico);
    }

    void jornada(Profissional profissional, int diaSemana, String inicio, String fim) {
        jdbc.update("insert into jornada_intervalo(profissional_id,dia_semana,hora_inicio,hora_fim) "
                + "values (?,?,?::time,?::time)", profissional.getId(), diaSemana, inicio, fim);
    }

    Usuario cliente(String nome) {
        return conta(PerfilUsuario.CLIENTE, null, null, nome);
    }

    Usuario conta(PerfilUsuario perfil, Unidade unidade, Profissional profissional) {
        return conta(perfil, unidade, profissional, perfil.name().toLowerCase());
    }

    private Usuario conta(PerfilUsuario perfil, Unidade unidade, Profissional profissional, String nome) {
        String email = nome.toLowerCase().replace(' ', '.') + "." + SEQUENCIA.incrementAndGet() + "@regressao.test";
        return usuarios.save(new Usuario(nome, email, email, "x", perfil, EstadoConta.ATIVA, unidade, profissional));
    }

    ResultActions como(Usuario quem, MockHttpServletRequestBuilder requisicao) throws Exception {
        return mvc.perform(requisicao.with(user(UsuarioPrincipal.from(quem))).with(csrf()));
    }

    ResultActions como(Usuario quem, MockHttpServletRequestBuilder requisicao, String json) throws Exception {
        return como(quem, requisicao.contentType(MediaType.APPLICATION_JSON).content(json));
    }

    /** Reserva pelo endpoint da filial com uma chave de idempotencia nova. */
    ResultActions reservar(Usuario quem, Equipe equipe, Profissional profissional, LocalDateTime inicio)
            throws Exception {
        return reservar(quem, equipe, equipe.corte(), profissional, inicio, UUID.randomUUID());
    }

    ResultActions reservar(Usuario quem, Equipe equipe, Servico servico, Profissional profissional,
                           LocalDateTime inicio, UUID chave) throws Exception {
        String avulso = quem.getPerfil() == PerfilUsuario.CLIENTE ? "" : ",\"clienteNome\":\"Cliente de balcao\"";
        return como(quem, post("/api/unidades/{id}/agendamentos", equipe.unidade().getId())
                        .header("Idempotency-Key", chave.toString()),
                "{\"servicoId\":" + servico.getId() + ",\"profissionalId\":" + profissional.getId()
                        + ",\"inicio\":\"" + inicio + "\"" + avulso + "}");
    }

    /** Consulta publica de horarios, sem sessao. */
    ResultActions horarios(Equipe equipe, Servico servico, LocalDate data, Profissional profissional)
            throws Exception {
        MockHttpServletRequestBuilder consulta = get("/api/unidades/{u}/servicos/{s}/horarios",
                equipe.unidade().getId(), servico.getId()).param("data", data.toString());
        if (profissional != null) {
            consulta.param("profissionalId", profissional.getId().toString());
        }
        return mvc.perform(consulta);
    }

    /** Inicios oferecidos pela consulta publica, no formato ISO da resposta. */
    List<String> inicios(Equipe equipe, Servico servico, LocalDate data, Profissional profissional)
            throws Exception {
        return campo(horarios(equipe, servico, data, profissional).andExpect(status().isOk()).andReturn(),
                "$.horarios[*].inicio");
    }

    static long id(MvcResult resultado) throws Exception {
        return ((Number) JsonPath.read(resultado.getResponse().getContentAsString(), "$.id")).longValue();
    }

    static <T> T campo(MvcResult resultado, String caminho) throws Exception {
        return JsonPath.read(resultado.getResponse().getContentAsString(), caminho);
    }

    int contar(String sql, Object... parametros) {
        return jdbc.queryForObject(sql, Integer.class, parametros);
    }
}
