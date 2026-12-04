package neoguide.project.controller;

import neoguide.project.dto.analista.AnalistaDecisaoRequest;
import neoguide.project.dto.analista.AnalistaProjetoDetalheResponse;
import neoguide.project.dto.analista.AnalistaProjetoResumoResponse;
import neoguide.project.exception.CalculoRecusadoException;
import neoguide.project.service.AnalistaService;
import neoguide.project.service.CalculoDemandaService.MemorialPdf;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Endpoints dedicados ao perfil ROLE_ANALISTA para gestão da fila e parecer de projetos. */
@RestController
@RequestMapping({"/api/v1/analista/projects", "/analista/projects"})
@PreAuthorize("hasAuthority('ROLE_ANALISTA')")
public class AnalistaController {

    private final AnalistaService analistaService;

    public AnalistaController(AnalistaService analistaService) {
        this.analistaService = analistaService;
    }

    @GetMapping
    public ResponseEntity<List<AnalistaProjetoResumoResponse>> listar(
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(analistaService.listarProjetos(status));
    }

    @GetMapping("/{id}")
    public ResponseEntity<AnalistaProjetoDetalheResponse> detalhar(@PathVariable("id") Long id) {
        return ResponseEntity.ok(analistaService.detalharProjeto(id));
    }

    @GetMapping("/{id}/memorial-pdf")
    public ResponseEntity<byte[]> memorialPdf(@PathVariable("id") Long id) {
        MemorialPdf memorial = analistaService.memorialPdf(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"memorial-" + memorial.protocolo() + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(memorial.conteudo());
    }

    @PatchMapping("/{id}/decisao")
    public ResponseEntity<AnalistaProjetoResumoResponse> decidir(
            @PathVariable("id") Long id,
            @RequestBody(required = false) AnalistaDecisaoRequest request) {
        return ResponseEntity.ok(analistaService.registrarDecisao(id, request));
    }

    @ExceptionHandler(CalculoRecusadoException.class)
    public ResponseEntity<ProblemDetail> tratarRegraDeCalculo(CalculoRecusadoException ex) {
        HttpStatus status = HttpStatus.valueOf(ex.getStatus());
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(status, ex.getMessage());
        problema.setTitle(status == HttpStatus.UNPROCESSABLE_ENTITY ? "Dados incompletos para o cálculo" : "Cálculo não permitido");
        problema.setProperty("regra", ex.getRegra());
        problema.setProperty("erros", ex.getErros());
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problema);
    }
}
