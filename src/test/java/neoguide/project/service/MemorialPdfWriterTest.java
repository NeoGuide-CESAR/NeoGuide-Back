package neoguide.project.service;

import com.lowagie.text.PageSize;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import neoguide.project.dto.calculo.CalculoResponse;
import neoguide.project.dto.calculo.CalculoResponse.AlertaResponse;
import neoguide.project.dto.calculo.CalculoResponse.BarramentoQdg;
import neoguide.project.dto.calculo.CalculoResponse.DimensionamentoEntrada;
import neoguide.project.dto.calculo.CalculoResponse.Enquadramento;
import neoguide.project.dto.calculo.CalculoResponse.ResumoDemandas;
import neoguide.project.service.pdf.CalculoMemorialPdfRenderer.CargaComumInfo;
import neoguide.project.service.pdf.CalculoMemorialPdfRenderer.CargasEspeciaisInfo;
import neoguide.project.service.pdf.CalculoMemorialPdfRenderer.ComercialInfo;
import neoguide.project.service.pdf.CalculoMemorialPdfRenderer.EmpreendimentoInfo;
import neoguide.project.service.pdf.CalculoMemorialPdfRenderer.MemorialDados;
import neoguide.project.service.pdf.CalculoMemorialPdfRenderer.TipologiaInfo;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MemorialPdfWriterTest {

    @Test
    @DisplayName("Gera PDF A4 válido com todas as seções normativas, demandas, dimensionamento e rodapé paginado")
    void geraMemorialCompletoEmA4() throws IOException {
        MemorialDados dados = criarDadosMistoAcima50Kva(List.of());
        byte[] pdf = MemorialPdfWriter.gerar(dados);

        assertTrue(pdf.length > 2000);
        String raw = new String(pdf, StandardCharsets.ISO_8859_1);
        assertTrue(raw.startsWith("%PDF-"));
        assertTrue(raw.contains("Premissas adotadas"));

        try (PdfReader reader = new PdfReader(pdf)) {
            int pages = reader.getNumberOfPages();
            assertTrue(pages >= 1);
            Rectangle box = reader.getPageSize(1);
            assertEquals(PageSize.A4.getWidth(), box.getWidth(), 1f);
            assertEquals(PageSize.A4.getHeight(), box.getHeight(), 1f);

            StringBuilder allText = new StringBuilder();
            PdfTextExtractor extractor = new PdfTextExtractor(reader);
            for (int i = 1; i <= pages; i++) {
                allText.append(extractor.getTextFromPage(i)).append('\n');
            }
            String text = allText.toString();

            assertTrue(text.contains("NEOGUIDE"));
            assertTrue(text.contains("PRJ-2026-0018"));
            assertTrue(text.contains("SELO: CONFORME"));
            assertTrue(text.contains("116,23 kVA"));
            assertTrue(text.contains("99,58 kVA"));
            assertTrue(text.contains("200 A"));
            assertTrue(text.contains("95 mm²"));
            assertTrue(text.contains("25 x 5 mm"));
            assertTrue(text.contains("CONFORMIDADE NORMATIVA VERIFICADA"));
            assertTrue(text.contains("Gerado pelo NeoGuide"));
            assertTrue(text.contains("Página 1 de"));
            assertTrue(text.contains("Edifício Residencial Boa Viagem"));
        }
    }

    @Test
    @DisplayName("Trata campos nulos do empreendimento com 'Não informado', exibe alertas e omite etapas vazias")
    void trataNulosEAlertasSemEtapas() throws IOException {
        CalculoResponse calculo = new CalculoResponse(
                10L, "PRJ-2026-0099", "CONCLUIDO", "CALCULADO",
                LocalDateTime.of(2026, 5, 10, 14, 30),
                new ResumoDemandas(
                        new BigDecimal("42.50"), BigDecimal.ZERO, BigDecimal.ZERO,
                        BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("42.50"), new BigDecimal("42.50")),
                new Enquadramento("BT_380_220V", new BigDecimal("300"), false,
                        "RESIDENCIAL_MULTIFAMILIAR", "RESIDENCIAL_MULTIFAMILIAR", null),
                new DimensionamentoEntrada(70, 1, "16 mm²", "16 mm²",
                        "PEAD 1 x 110 mm / aço 1 x 100 mm", "DIS-NOR-053 Anexo II Tabela 2", new BigDecimal("64.57")),
                new BarramentoQdg("25 x 3", 250, "DIS-NOR-053 Anexo II Tabela 3"),
                List.of(new AlertaResponse("demanda_ate_50_kva", "INFO",
                        "Projetos até 50 kVA seguem critério simplificado de ligação.", "tipoEdificacao")),
                "CONFORME"
        );
        EmpreendimentoInfo emp = new EmpreendimentoInfo(
                "PRJ-2026-0099", null, null, null, null, null, null, null, null);
        MemorialDados dados = new MemorialDados(emp, calculo, List.of(), List.of(), List.of(), null,
                PremissasNormativas.TODAS);

        byte[] pdf = MemorialPdfWriter.gerar(dados);
        try (PdfReader reader = new PdfReader(pdf)) {
            PdfTextExtractor extractor = new PdfTextExtractor(reader);
            StringBuilder sb = new StringBuilder();
            for (int i = 1; i <= reader.getNumberOfPages(); i++) {
                sb.append(extractor.getTextFromPage(i)).append('\n');
            }
            String text = sb.toString();
            assertFalse(text.contains("null"));
            assertTrue(text.contains("Não informado"));
            assertFalse(text.contains("4. RESUMO DAS CARGAS DECLARADAS"));
            assertTrue(text.contains("critério simplificado"));
        }
    }

    @Test
    @DisplayName("Exibe selo COM ALERTAS e lista de alertas quando existirem pendências")
    void exibeSeloComAlertas() throws IOException {
        MemorialDados dados = criarDadosMistoAcima50Kva(List.of(
                new AlertaResponse("rele_ajustavel", "INFO",
                        "Disjuntor de 250 A ou mais: relé de sobrecorrente ajustável.", "disjuntorGeral"),
                new AlertaResponse("corrente_projeto_acima_disjuntor", "ALERTA",
                        "A corrente de projeto supera o disjuntor geral.", "disjuntorGeral")
        ));

        byte[] pdf = MemorialPdfWriter.gerar(dados);
        try (PdfReader reader = new PdfReader(pdf)) {
            String text = new PdfTextExtractor(reader).getTextFromPage(1)
                    + (reader.getNumberOfPages() > 1 ? new PdfTextExtractor(reader).getTextFromPage(2) : "");
            assertTrue(text.contains("SELO: COM ALERTAS"));
            assertTrue(text.contains("corrente de projeto supera o disjuntor geral"));
        }
    }

    static MemorialDados criarDadosMistoAcima50Kva(List<AlertaResponse> alertas) {
        String selo = alertas.stream().anyMatch(a -> "ALERTA".equals(a.nivel())) ? "COM_ALERTAS" : "CONFORME";
        CalculoResponse calculo = new CalculoResponse(
                18L, "PRJ-2026-0018", "CONCLUIDO", "CALCULADO",
                LocalDateTime.of(2026, 12, 4, 15, 45),
                new ResumoDemandas(
                        new BigDecimal("54.80"),
                        new BigDecimal("18.45"),
                        new BigDecimal("16.30"),
                        new BigDecimal("10.03"),
                        new BigDecimal("16.65"),
                        new BigDecimal("116.23"),
                        new BigDecimal("99.58")),
                new Enquadramento("BT_380_220V", new BigDecimal("225"), false,
                        "RESIDENCIAL_MULTIFAMILIAR", "MISTO",
                        "edificação residencial com espaços comerciais, tratada como mista"),
                new DimensionamentoEntrada(200, 1, "95 mm²", "95 mm²",
                        "PEAD 1 x 110 mm / aço 1 x 100 mm", "DIS-NOR-053 Anexo II Tabela 2", new BigDecimal("151.29")),
                new BarramentoQdg("25 x 5", 340, "DIS-NOR-053 Anexo II Tabela 3"),
                alertas,
                selo
        );
        EmpreendimentoInfo emp = new EmpreendimentoInfo(
                "PRJ-2026-0018",
                "Edifício Residencial Boa Viagem",
                "Recife / PE",
                "51020-000",
                "Av. Conselheiro Aguiar, 1450 - Boa Viagem",
                "Ligação nova",
                "380_220V",
                "Eng. Marina Cavalcanti",
                "PE-048921-D"
        );
        List<TipologiaInfo> tipologias = List.of(
                new TipologiaInfo("Apartamento Tipo 2 Quartos", new BigDecimal("68.50"), 16, false),
                new TipologiaInfo("Studio Compacto", new BigDecimal("32.00"), 8, true)
        );
        List<CargaComumInfo> cargas = List.of(
                new CargaComumInfo("ILUMINACAO_TUG", "Iluminação e Tomadas Áreas Comuns", 1,
                        new BigDecimal("6.40"), new BigDecimal("0.80"), new BigDecimal("0.85"), false),
                new CargaComumInfo("MOTORES", "Elevador Social 10 CV", 2,
                        new BigDecimal("7.36"), new BigDecimal("0.86"), new BigDecimal("0.75"), false),
                new CargaComumInfo("MOTORES", "Bomba de Recalque 3 CV", 2,
                        new BigDecimal("2.21"), new BigDecimal("0.85"), new BigDecimal("1.00"), true)
        );
        List<ComercialInfo> comerciais = List.of(
                new ComercialInfo("Loja 01 - Térreo", "Comércio Varejista / Café",
                        new BigDecimal("85.00"), new BigDecimal("15.00"), new BigDecimal("1.00"))
        );
        CargasEspeciaisInfo especiais = new CargasEspeciaisInfo(
                4, new BigDecimal("7.40"), new BigDecimal("15.00"), new BigDecimal("12.00"), true);

        return new MemorialDados(emp, calculo, tipologias, cargas, comerciais, especiais,
                PremissasNormativas.TODAS);
    }
}
