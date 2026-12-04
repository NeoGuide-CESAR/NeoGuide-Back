package neoguide.project.service;

import neoguide.project.dto.CommercialUnitItemResponse;
import neoguide.project.dto.ProjectResponse;
import neoguide.project.dto.analista.AnalistaDecisaoRequest;
import neoguide.project.dto.analista.AnalistaProjetoDetalheResponse;
import neoguide.project.dto.analista.AnalistaProjetoResumoResponse;
import neoguide.project.dto.calculo.CalculoResponse;
import neoguide.project.dto.calculo.EtapasProjetoResponse;
import neoguide.project.exception.BusinessException;
import neoguide.project.exception.CalculoRecusadoException;
import neoguide.project.exception.ConflictException;
import neoguide.project.exception.ResourceNotFoundException;
import neoguide.project.model.Project;
import neoguide.project.model.ProjectStatus;
import neoguide.project.repository.CommercialUnitRepository;
import neoguide.project.repository.DemandResultRepository;
import neoguide.project.repository.ProjectRepository;
import neoguide.project.service.CalculoDemandaService.MemorialPdf;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

/** Operações da fila de análise técnica para o perfil ROLE_ANALISTA. */
@Service
public class AnalistaService {

    private static final List<ProjectStatus> STATUS_PENDENTES = List.of(
            ProjectStatus.RASCUNHO,
            ProjectStatus.EM_ANALISE,
            ProjectStatus.AGUARDANDO_CORRECAO
    );

    private final ProjectRepository projectRepository;
    private final CommercialUnitRepository commercialUnitRepository;
    private final DemandResultRepository demandResultRepository;
    private final EstadoEtapasService estadoEtapasService;
    private final CalculoDemandaService calculoDemandaService;

    public AnalistaService(ProjectRepository projectRepository,
                           CommercialUnitRepository commercialUnitRepository,
                           DemandResultRepository demandResultRepository,
                           EstadoEtapasService estadoEtapasService,
                           CalculoDemandaService calculoDemandaService) {
        this.projectRepository = projectRepository;
        this.commercialUnitRepository = commercialUnitRepository;
        this.demandResultRepository = demandResultRepository;
        this.estadoEtapasService = estadoEtapasService;
        this.calculoDemandaService = calculoDemandaService;
    }

    @Transactional(readOnly = true)
    public List<AnalistaProjetoResumoResponse> listarProjetos(String statusParam) {
        List<ProjectStatus> statuses = resolverStatuses(statusParam);
        return projectRepository.findAtivosByStatusInOrderByFilaAsc(statuses).stream()
                .filter(p -> CepService.isAreaConcessaoNeoenergia(p.getUf(), p.getMunicipio()))
                .map(this::toResumo)
                .toList();
    }

    @Transactional(readOnly = true)
    public AnalistaProjetoDetalheResponse detalharProjeto(Long id) {
        Project project = buscarProjetoAtivo(id);

        List<CommercialUnitItemResponse> espacos = commercialUnitRepository.findByProjectIdOrderByIdAsc(id).stream()
                .map(CommercialUnitItemResponse::from)
                .toList();
        ProjectResponse projeto = ProjectResponse.from(project)
                .comEspacosComerciais(espacos)
                .comEstados(estadoEtapasService.etapas(project), estadoEtapasService.tipoEnquadramento(project));

        CalculoResponse calculo = obterCalculoSeguro(project);
        EtapasProjetoResponse etapas = project.getUser() != null
                ? calculoDemandaService.etapas(id, project.getUser().getId())
                : null;

        String emailProjetista = project.getUser() != null ? project.getUser().getEmail() : null;
        return new AnalistaProjetoDetalheResponse(projeto, emailProjetista, calcularDiasNaFila(project), calculo, etapas);
    }

    @Transactional(readOnly = true)
    public MemorialPdf memorialPdf(Long id) {
        Project project = buscarProjetoAtivo(id);
        if (project.getUser() == null) {
            throw new ResourceNotFoundException("Projeto sem projetista associado: " + id);
        }
        return calculoDemandaService.memorialPdf(id, project.getUser().getId());
    }

    @Transactional
    public AnalistaProjetoResumoResponse registrarDecisao(Long id, AnalistaDecisaoRequest request) {
        ProjectStatus novaSituacao = parseDecisao(request);
        Project project = buscarProjetoAtivo(id);

        if (project.getStatus() == ProjectStatus.APROVADO || project.getStatus() == ProjectStatus.REPROVADO) {
            throw new ConflictException(
                    "Projeto já possui decisão final registrada. Situação atual: " + project.getStatus().getDescricao());
        }

        project.setStatus(novaSituacao);
        project.setUpdatedAt(LocalDateTime.now());
        Project saved = projectRepository.save(project);
        return toResumo(saved);
    }

    static long calcularDiasNaFila(Project project) {
        LocalDateTime ref = project.getDataSubmissao() != null ? project.getDataSubmissao() : project.getCreatedAt();
        if (ref == null) {
            return 0L;
        }
        return Math.max(0L, ChronoUnit.DAYS.between(ref.toLocalDate(), LocalDate.now()));
    }

    private Project buscarProjetoAtivo(Long id) {
        return projectRepository.findByIdAndAtivoTrue(id)
                .orElseThrow(() -> new ResourceNotFoundException("Projeto não encontrado com id " + id));
    }

    private AnalistaProjetoResumoResponse toResumo(Project project) {
        CalculoResponse calculo = obterCalculoSeguro(project);
        BigDecimal demandaTotal = calculo != null && calculo.resumoDemandas() != null
                ? calculo.resumoDemandas().ded()
                : null;
        String selo = calculo != null ? calculo.seloConformidade() : null;

        return new AnalistaProjetoResumoResponse(
                project.getId(),
                project.getProtocolo(),
                project.getTitulo(),
                project.getMunicipio(),
                project.getUf(),
                project.getTipoEdificacao() != null ? project.getTipoEdificacao().name() : null,
                project.getTipoEdificacao() != null ? project.getTipoEdificacao().getDescricao() : null,
                project.getTensaoFornecimento(),
                project.getResponsavel(),
                project.getCrea(),
                project.getUser() != null ? project.getUser().getEmail() : null,
                project.getStatus() != null ? project.getStatus().name() : null,
                project.getStatus() != null ? project.getStatus().getDescricao() : null,
                project.getDataSubmissao(),
                project.getUpdatedAt(),
                calcularDiasNaFila(project),
                demandaTotal,
                selo
        );
    }

    private CalculoResponse obterCalculoSeguro(Project project) {
        if (project.getUser() == null
                || demandResultRepository.findTopByProjectIdOrderByCalculadoEmDescIdDesc(project.getId()).isEmpty()) {
            return null;
        }
        try {
            return calculoDemandaService.resultado(project.getId(), project.getUser().getId());
        } catch (CalculoRecusadoException ignored) {
            return null;
        }
    }

    private static List<ProjectStatus> resolverStatuses(String statusParam) {
        if (statusParam == null || statusParam.isBlank()) {
            return STATUS_PENDENTES;
        }
        try {
            return List.of(ProjectStatus.valueOf(statusParam.trim().toUpperCase()));
        } catch (IllegalArgumentException e) {
            throw new BusinessException("Status de projeto inválido: " + statusParam);
        }
    }

    private static ProjectStatus parseDecisao(AnalistaDecisaoRequest request) {
        if (request == null || request.decisao() == null || request.decisao().isBlank()) {
            throw new BusinessException("Decisão é obrigatória (APROVADO ou REPROVADO)");
        }
        String valor = request.decisao().trim().toUpperCase();
        if ("APROVADO".equals(valor)) {
            return ProjectStatus.APROVADO;
        }
        if ("REPROVADO".equals(valor)) {
            return ProjectStatus.REPROVADO;
        }
        throw new BusinessException("Decisão inválida. Valores aceitos: APROVADO ou REPROVADO");
    }
}
