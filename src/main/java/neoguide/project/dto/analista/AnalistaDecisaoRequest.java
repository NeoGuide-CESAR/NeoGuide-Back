package neoguide.project.dto.analista;

/** Decisão do analista sobre um projeto em análise (APROVADO ou REPROVADO). */
public record AnalistaDecisaoRequest(
        String decisao,
        String observacao
) {
}
