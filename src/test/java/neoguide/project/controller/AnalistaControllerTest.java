package neoguide.project.controller;

import neoguide.project.model.Project;
import neoguide.project.model.ProjectStatus;
import neoguide.project.model.ResidentialTypology;
import neoguide.project.model.TipoEdificacao;
import neoguide.project.model.User;
import neoguide.project.model.UserRole;
import neoguide.project.repository.ProjectRepository;
import neoguide.project.repository.ResidentialTypologyRepository;
import neoguide.project.repository.UserRepository;
import neoguide.project.security.jwt.JwtService;
import neoguide.project.support.TestDatabaseCleaner;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AnalistaControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private ProjectRepository projectRepository;
    @Autowired
    private ResidentialTypologyRepository residentialTypologyRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtService jwtService;
    @Autowired
    private TestDatabaseCleaner testDatabaseCleaner;

    private User analista;
    private User projetista;
    private String tokenAnalista;
    private String tokenProjetista;

    @BeforeEach
    void setUp() {
        testDatabaseCleaner.cleanOperationalTables();

        analista = userRepository.save(new User(
                "Carlos Analista",
                "analista@neoenergia.com",
                passwordEncoder.encode("SenhaForte@123"),
                "00000000000",
                UserRole.ROLE_ANALISTA));
        projetista = userRepository.save(new User(
                "Maria Projetista",
                "maria@projetista.com",
                passwordEncoder.encode("SenhaForte@123"),
                "11111111111",
                UserRole.ROLE_PROJETISTA));

        tokenAnalista = jwtService.generateToken(analista);
        tokenProjetista = jwtService.generateToken(projetista);
    }

    @AfterEach
    void tearDown() {
        testDatabaseCleaner.cleanOperationalTables();
    }

    private Project criarProjeto(String protocolo, String titulo, ProjectStatus status, LocalDateTime dataSubmissao) {
        return criarProjeto(protocolo, titulo, "Recife", "PE", status, dataSubmissao);
    }

    private Project criarProjeto(String protocolo, String titulo, String municipio, String uf,
                                 ProjectStatus status, LocalDateTime dataSubmissao) {
        Project p = new Project();
        p.setUser(projetista);
        p.setProtocolo(protocolo);
        p.setTitulo(titulo);
        p.setTipoEdificacao(TipoEdificacao.RESIDENCIAL_MULTIFAMILIAR);
        p.setTensaoFornecimento("380_220V");
        p.setMunicipio(municipio);
        p.setUf(uf);
        p.setCep("50050000");
        p.setEndereco("Rua do Exemplo, 120");
        p.setResponsavel("Eng. Maria Silva");
        p.setCrea("CREA-PE 12345");
        p.setStatus(status);
        p.setDataSubmissao(dataSubmissao);
        p.setCreatedAt(dataSubmissao != null ? dataSubmissao : LocalDateTime.now());
        return projectRepository.save(p);
    }

    @Test
    @DisplayName("Projetista recebe 403 Forbidden em qualquer endpoint de analista e anônimo recebe 401")
    void segurancaApenasAnalista() throws Exception {
        Project p = criarProjeto("PRJ-2026-9001", "Residencial Acesso", ProjectStatus.EM_ANALISE, LocalDateTime.now().minusDays(2));

        mockMvc.perform(get("/api/v1/analista/projects"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/analista/projects")
                        .header("Authorization", "Bearer " + tokenProjetista))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/analista/projects/" + p.getId())
                        .header("Authorization", "Bearer " + tokenProjetista))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/analista/projects/" + p.getId() + "/decisao")
                        .header("Authorization", "Bearer " + tokenProjetista)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decisao\":\"APROVADO\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("GET /api/v1/analista/projects lista pendentes reais (RASCUNHO, EM_ANALISE, AGUARDANDO_CORRECAO) ordenados e respeita filtro explícito")
    void listarFilaPendenteOrdenadaComDiasNaFila() throws Exception {
        LocalDateTime agora = LocalDateTime.now();
        criarProjeto("PRJ-2026-0001", "Mais recente (1 dia)", ProjectStatus.EM_ANALISE, agora.minusDays(1));
        Project maisAntigo = criarProjeto("PRJ-2026-0002", "Mais antigo (6 dias)", ProjectStatus.EM_ANALISE, agora.minusDays(6));
        criarProjeto("PRJ-2026-0003", "Já aprovado", ProjectStatus.APROVADO, agora.minusDays(10));
        criarProjeto("PRJ-2026-0004", "Ainda rascunho", ProjectStatus.RASCUNHO, agora.minusDays(8));
        criarProjeto("PRJ-2026-0006", "Aguardando correção", ProjectStatus.AGUARDANDO_CORRECAO, agora.minusDays(4));
        criarProjeto("PRJ-2026-0007", "Já reprovado", ProjectStatus.REPROVADO, agora.minusDays(12));

        Project inativo = criarProjeto("PRJ-2026-0005", "Inativo", ProjectStatus.EM_ANALISE, agora.minusDays(20));
        inativo.setAtivo(false);
        projectRepository.save(inativo);

        // Calcula o mais antigo em análise para confirmar retorno de demandaTotalKva e seloConformidade
        residentialTypologyRepository.save(new ResidentialTypology(maisAntigo, "Tipologia 60m²",
                new BigDecimal("60"), 10, false, null, null));
        mockMvc.perform(post("/api/v1/projects/" + maisAntigo.getId() + "/calcular")
                        .header("Authorization", "Bearer " + tokenProjetista))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/analista/projects")
                        .header("Authorization", "Bearer " + tokenAnalista))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(4)))
                .andExpect(jsonPath("$[0].protocolo").value("PRJ-2026-0004"))
                .andExpect(jsonPath("$[0].status").value("RASCUNHO"))
                .andExpect(jsonPath("$[1].protocolo").value("PRJ-2026-0002"))
                .andExpect(jsonPath("$[1].diasNaFila").value(6))
                .andExpect(jsonPath("$[1].emailProjetista").value("maria@projetista.com"))
                .andExpect(jsonPath("$[1].demandaTotalKva").isNumber())
                .andExpect(jsonPath("$[1].seloConformidade").value("CONFORME"))
                .andExpect(jsonPath("$[2].protocolo").value("PRJ-2026-0006"))
                .andExpect(jsonPath("$[2].status").value("AGUARDANDO_CORRECAO"))
                .andExpect(jsonPath("$[3].protocolo").value("PRJ-2026-0001"))
                .andExpect(jsonPath("$[3].diasNaFila").value(1))
                .andExpect(jsonPath("$[3].demandaTotalKva").value(nullValue()));

        mockMvc.perform(get("/api/v1/analista/projects?status=EM_ANALISE")
                        .header("Authorization", "Bearer " + tokenAnalista))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].protocolo").value("PRJ-2026-0002"))
                .andExpect(jsonPath("$[1].protocolo").value("PRJ-2026-0001"));
    }

    @Test
    @DisplayName("GET /api/v1/analista/projects filtra apenas área de concessão Neoenergia PE (PE e Pedras de Fogo - PB)")
    void listarFiltraAreaConcessaoNeoenergiaPe() throws Exception {
        LocalDateTime agora = LocalDateTime.now();
        criarProjeto("PRJ-PE-01", "Recife PE", "Recife", "PE", ProjectStatus.EM_ANALISE, agora.minusDays(5));
        criarProjeto("PRJ-PE-02", "Caruaru texto UF", "Caruaru - PE", null, ProjectStatus.RASCUNHO, agora.minusDays(4));
        criarProjeto("PRJ-PB-01", "Pedras de Fogo PB", "Pedras de Fogo", "PB", ProjectStatus.EM_ANALISE, agora.minusDays(3));
        criarProjeto("PRJ-PB-02", "Pedras de Fogo variação", "  Pédras   de Fogo - pb ", null, ProjectStatus.AGUARDANDO_CORRECAO, agora.minusDays(2));

        criarProjeto("PRJ-RN-01", "Natal RN", "Natal - RN", null, ProjectStatus.EM_ANALISE, agora.minusDays(6));
        criarProjeto("PRJ-BA-01", "Salvador BA", "Salvador", "BA", ProjectStatus.EM_ANALISE, agora.minusDays(6));
        criarProjeto("PRJ-PB-03", "João Pessoa PB", "João Pessoa", "PB", ProjectStatus.EM_ANALISE, agora.minusDays(6));
        criarProjeto("PRJ-SP-01", "Campinas SP", "Campinas", "SP", ProjectStatus.RASCUNHO, agora.minusDays(6));

        mockMvc.perform(get("/api/v1/analista/projects")
                        .header("Authorization", "Bearer " + tokenAnalista))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(4)))
                .andExpect(jsonPath("$[0].protocolo").value("PRJ-PE-01"))
                .andExpect(jsonPath("$[1].protocolo").value("PRJ-PE-02"))
                .andExpect(jsonPath("$[2].protocolo").value("PRJ-PB-01"))
                .andExpect(jsonPath("$[3].protocolo").value("PRJ-PB-02"));
    }

    @Test
    @DisplayName("GET /api/v1/analista/projects/{id} retorna detalhe completo mesmo sem cálculo e memorial PDF quando calculado")
    void detalharEMemorialPdf() throws Exception {
        Project semCalculo = criarProjeto("PRJ-2026-0010", "Sem cálculo", ProjectStatus.EM_ANALISE, LocalDateTime.now().minusDays(3));

        mockMvc.perform(get("/api/v1/analista/projects/" + semCalculo.getId())
                        .header("Authorization", "Bearer " + tokenAnalista))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.projeto.protocolo").value("PRJ-2026-0010"))
                .andExpect(jsonPath("$.emailProjetista").value("maria@projetista.com"))
                .andExpect(jsonPath("$.diasNaFila").value(3))
                .andExpect(jsonPath("$.calculo").value(nullValue()))
                .andExpect(jsonPath("$.etapas").isNotEmpty());

        residentialTypologyRepository.save(new ResidentialTypology(semCalculo, "Tipologia 70m²",
                new BigDecimal("70"), 8, false, null, null));
        mockMvc.perform(post("/api/v1/projects/" + semCalculo.getId() + "/calcular")
                        .header("Authorization", "Bearer " + tokenProjetista))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/analista/projects/" + semCalculo.getId())
                        .header("Authorization", "Bearer " + tokenAnalista))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.calculo.resumoDemandas.ded").isNumber())
                .andExpect(jsonPath("$.etapas.residencial.tipologias", hasSize(1)));

        mockMvc.perform(get("/api/v1/analista/projects/" + semCalculo.getId() + "/memorial-pdf")
                        .header("Authorization", "Bearer " + tokenAnalista))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andExpect(header().string("Content-Disposition", containsString("memorial-PRJ-2026-0010.pdf")));
    }

    @Test
    @DisplayName("PATCH /api/v1/analista/projects/{id}/decisao aprova/reprova pendentes e retorna 409 se já decidido")
    void aprovarReprovarEConflito() throws Exception {
        Project p1 = criarProjeto("PRJ-2026-0021", "Para aprovar", ProjectStatus.EM_ANALISE, LocalDateTime.now().minusDays(2));
        Project p2 = criarProjeto("PRJ-2026-0022", "Para reprovar", ProjectStatus.EM_ANALISE, LocalDateTime.now().minusDays(4));
        Project p3 = criarProjeto("PRJ-2026-0023", "Em rascunho", ProjectStatus.RASCUNHO, LocalDateTime.now().minusDays(1));
        Project p4 = criarProjeto("PRJ-2026-0024", "Aguardando correção", ProjectStatus.AGUARDANDO_CORRECAO, LocalDateTime.now().minusDays(3));

        mockMvc.perform(patch("/api/v1/analista/projects/" + p1.getId() + "/decisao")
                        .header("Authorization", "Bearer " + tokenAnalista)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decisao\":\"APROVADO\",\"observacao\":\"Conforme norma\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APROVADO"))
                .andExpect(jsonPath("$.statusDescricao").value("Aprovado"));

        Project p1Atualizado = projectRepository.findById(p1.getId()).orElseThrow();
        assertEquals(ProjectStatus.APROVADO, p1Atualizado.getStatus());
        assertNotNull(p1Atualizado.getUpdatedAt());

        // Tentar decidir novamente após aprovado retorna 409 Conflict
        mockMvc.perform(patch("/api/v1/analista/projects/" + p1.getId() + "/decisao")
                        .header("Authorization", "Bearer " + tokenAnalista)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decisao\":\"REPROVADO\"}"))
                .andExpect(status().isConflict());

        mockMvc.perform(patch("/api/v1/analista/projects/" + p2.getId() + "/decisao")
                        .header("Authorization", "Bearer " + tokenAnalista)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decisao\":\"REPROVADO\",\"observacao\":\"Disjuntor fora da tabela\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REPROVADO"))
                .andExpect(jsonPath("$.statusDescricao").value("Reprovado"));

        // Tentar decidir novamente após reprovado retorna 409 Conflict
        mockMvc.perform(patch("/api/v1/analista/projects/" + p2.getId() + "/decisao")
                        .header("Authorization", "Bearer " + tokenAnalista)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decisao\":\"APROVADO\"}"))
                .andExpect(status().isConflict());

        // Projeto pendente em RASCUNHO ou AGUARDANDO_CORRECAO pode receber decisão
        mockMvc.perform(patch("/api/v1/analista/projects/" + p3.getId() + "/decisao")
                        .header("Authorization", "Bearer " + tokenAnalista)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decisao\":\"APROVADO\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APROVADO"));

        mockMvc.perform(patch("/api/v1/analista/projects/" + p4.getId() + "/decisao")
                        .header("Authorization", "Bearer " + tokenAnalista)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decisao\":\"REPROVADO\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REPROVADO"));
    }
}
