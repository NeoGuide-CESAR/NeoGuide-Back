package neoguide.project.dto.analista;

import neoguide.project.dto.ProjectResponse;
import neoguide.project.dto.calculo.CalculoResponse;
import neoguide.project.dto.calculo.EtapasProjetoResponse;

/** Detalhamento completo de um projeto para análise técnica. */
public record AnalistaProjetoDetalheResponse(
        ProjectResponse projeto,
        String emailProjetista,
        long diasNaFila,
        CalculoResponse calculo,
        EtapasProjetoResponse etapas
) {
}
