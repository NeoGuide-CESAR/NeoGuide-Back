package neoguide.project.dto.analista;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Resumo de projeto na fila do analista da distribuidora. */
public record AnalistaProjetoResumoResponse(
        Long id,
        String protocolo,
        String titulo,
        String municipio,
        String uf,
        String tipoEdificacao,
        String tipoEdificacaoDescricao,
        String tensaoFornecimento,
        String responsavel,
        String crea,
        String emailProjetista,
        String status,
        String statusDescricao,
        LocalDateTime dataSubmissao,
        LocalDateTime updatedAt,
        long diasNaFila,
        BigDecimal demandaTotalKva,
        String seloConformidade
) {
}
