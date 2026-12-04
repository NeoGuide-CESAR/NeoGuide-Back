package neoguide.project.service.pdf;

import com.lowagie.text.Chunk;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.ColumnText;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfTemplate;
import com.lowagie.text.pdf.PdfWriter;
import neoguide.project.dto.calculo.CalculoResponse;
import neoguide.project.dto.calculo.CalculoResponse.AlertaResponse;
import neoguide.project.dto.calculo.CalculoResponse.BarramentoQdg;
import neoguide.project.dto.calculo.CalculoResponse.DimensionamentoEntrada;
import neoguide.project.dto.calculo.CalculoResponse.Enquadramento;
import neoguide.project.dto.calculo.CalculoResponse.ResumoDemandas;
import neoguide.project.dto.normas.PremissaResponse;
import neoguide.project.model.TipoEdificacao;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Renderizador OpenPDF do memorial técnico de cálculo de demanda em baixa tensão (A4).
 * Segue a paleta oficial NeoGuide e a estrutura normativa DIS-NOR-053 / DIS-NOR-030.
 */
public final class CalculoMemorialPdfRenderer {

    private static final Color GREEN_DEEP = new Color(0, 64, 42);      // #00402A
    private static final Color GREEN_PRIMARY = new Color(0, 127, 51);  // #007F33
    private static final Color GREEN_ACCENT = new Color(0, 164, 67);   // #00A443
    private static final Color MINT_BG = new Color(232, 245, 236);     // #E8F5EC
    private static final Color MINT_SOFT_TEXT = new Color(209, 235, 218);
    private static final Color TEXT_PRIMARY = new Color(33, 47, 43);   // #212F2B
    private static final Color TEXT_SECONDARY = new Color(97, 93, 90); // #615D5A
    private static final Color BORDER_TECH = new Color(216, 207, 199); // #D8CFC7
    private static final Color ZEBRA_BG = new Color(246, 248, 247);    // #F6F8F7
    private static final Color WARN_TEXT = new Color(138, 75, 0);      // #8A4B00
    private static final Color WARN_BG = new Color(255, 244, 229);     // #FFF4E5
    private static final Color ERR_TEXT = new Color(183, 16, 16);      // #B71010
    private static final Color ERR_BG = new Color(253, 237, 237);      // #FDEDED

    private static final Font F_EYEBROW = new Font(Font.HELVETICA, 7.5f, Font.BOLD, MINT_SOFT_TEXT);
    private static final Font F_HEADER_TITLE = new Font(Font.HELVETICA, 11.2f, Font.BOLD, Color.WHITE);
    private static final Font F_HEADER_SUB = new Font(Font.HELVETICA, 7.5f, Font.NORMAL, MINT_SOFT_TEXT);
    private static final Font F_PROTO_LABEL = new Font(Font.HELVETICA, 6.5f, Font.BOLD, MINT_SOFT_TEXT);
    private static final Font F_PROTO_VAL = new Font(Font.HELVETICA, 11.5f, Font.BOLD, Color.WHITE);

    private static final Font F_SECTION = new Font(Font.HELVETICA, 9f, Font.BOLD, GREEN_DEEP);
    private static final Font F_SUBSECTION = new Font(Font.HELVETICA, 8f, Font.BOLD, GREEN_PRIMARY);
    private static final Font F_TH = new Font(Font.HELVETICA, 7.5f, Font.BOLD, Color.WHITE);
    private static final Font F_KEY = new Font(Font.HELVETICA, 7.5f, Font.BOLD, TEXT_SECONDARY);
    private static final Font F_VAL = new Font(Font.HELVETICA, 8f, Font.NORMAL, TEXT_PRIMARY);
    private static final Font F_VAL_BOLD = new Font(Font.HELVETICA, 8f, Font.BOLD, TEXT_PRIMARY);
    private static final Font F_TD = new Font(Font.HELVETICA, 7.5f, Font.NORMAL, TEXT_PRIMARY);
    private static final Font F_TD_BOLD = new Font(Font.HELVETICA, 7.5f, Font.BOLD, TEXT_PRIMARY);
    private static final Font F_TD_MUTED = new Font(Font.HELVETICA, 7f, Font.NORMAL, TEXT_SECONDARY);
    private static final Font F_TOTAL = new Font(Font.HELVETICA, 8f, Font.BOLD, GREEN_DEEP);
    private static final Font F_NORM_REF = new Font(Font.HELVETICA, 7.2f, Font.BOLD, GREEN_PRIMARY);

    private static final Font F_CARD_LABEL = new Font(Font.HELVETICA, 7.5f, Font.BOLD, GREEN_DEEP);
    private static final Font F_CARD_VAL_DEEP = new Font(Font.HELVETICA, 17f, Font.BOLD, GREEN_DEEP);
    private static final Font F_CARD_VAL_PRIM = new Font(Font.HELVETICA, 17f, Font.BOLD, GREEN_PRIMARY);
    private static final Font F_CARD_DESC = new Font(Font.HELVETICA, 7f, Font.NORMAL, TEXT_SECONDARY);

    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final BigDecimal CEM = new BigDecimal("100");
    private static final String NAO_INFORMADO = "Não informado";

    private CalculoMemorialPdfRenderer() {
    }

    public static byte[] render(MemorialDados dados) {
        if (dados == null || dados.calculo() == null) {
            throw new IllegalArgumentException("Dados do memorial são obrigatórios.");
        }
        String protocolo = safe(dados.calculo().protocolo(),
                dados.empreendimento() != null ? dados.empreendimento().protocolo() : null);

        // Mantém fluxos de texto legíveis em WinAnsi sem alterar permanentemente o padrão global do OpenPDF.
        synchronized (CalculoMemorialPdfRenderer.class) {
            boolean previousCompress = Document.compress;
            Document.compress = false;
            try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                Document doc = new Document(PageSize.A4, 36f, 36f, 28f, 44f);
                PdfWriter writer = PdfWriter.getInstance(doc, out);
                writer.setPageEvent(new MemorialFooterEvent(protocolo));
                doc.open();

                renderHeaderBanner(doc, dados);
                renderSection1Identificacao(doc, writer, dados);
                renderSection2Demandas(doc, writer, dados.calculo());
                renderSection3EntradaProtecao(doc, writer, dados.calculo());
                renderSection4Etapas(doc, writer, dados);
                renderSection5Alertas(doc, writer, dados.calculo().alertas());
                renderSection6Premissas(doc, writer, dados.premissas());

                doc.close();
                return out.toByteArray();
            } catch (Exception e) {
                throw new IllegalStateException("Erro ao renderizar memorial em PDF: " + e.getMessage(), e);
            } finally {
                Document.compress = previousCompress;
            }
        }
    }

    // ---------------------------------------------------------------- Cabeçalho Institucional

    private static void renderHeaderBanner(Document doc, MemorialDados dados) throws DocumentException {
        CalculoResponse c = dados.calculo();
        PdfPTable banner = new PdfPTable(2);
        banner.setWidthPercentage(100);
        banner.setWidths(new float[]{70f, 30f});
        banner.setSpacingAfter(8f);

        PdfPCell left = new PdfPCell();
        left.setBackgroundColor(GREEN_DEEP);
        left.setBorder(Rectangle.BOTTOM);
        left.setBorderColorBottom(GREEN_ACCENT);
        left.setBorderWidthBottom(2.5f);
        left.setPaddingTop(11f);
        left.setPaddingBottom(11f);
        left.setPaddingLeft(14f);
        left.setPaddingRight(10f);
        left.setVerticalAlignment(Element.ALIGN_MIDDLE);

        Paragraph pEyebrow = new Paragraph("NEOGUIDE · NEOENERGIA PERNAMBUCO", F_EYEBROW);
        pEyebrow.setSpacingAfter(2f);
        left.addElement(pEyebrow);

        Paragraph pTitle = new Paragraph("MEMORIAL TÉCNICO DE CÁLCULO DE DEMANDA ELÉTRICA", F_HEADER_TITLE);
        pTitle.setLeading(15f);
        pTitle.setSpacingAfter(3f);
        left.addElement(pTitle);

        Paragraph pSub = new Paragraph(
                "Dimensionamento em Baixa Tensão — DIS-NOR-053 (Rev. 06) e DIS-NOR-030 (Rev. 07)",
                F_HEADER_SUB);
        left.addElement(pSub);

        PdfPCell right = new PdfPCell();
        right.setBackgroundColor(GREEN_DEEP);
        right.setBorder(Rectangle.BOTTOM);
        right.setBorderColorBottom(GREEN_ACCENT);
        right.setBorderWidthBottom(2.5f);
        right.setPaddingTop(10f);
        right.setPaddingBottom(10f);
        right.setPaddingLeft(8f);
        right.setPaddingRight(14f);
        right.setHorizontalAlignment(Element.ALIGN_RIGHT);
        right.setVerticalAlignment(Element.ALIGN_MIDDLE);

        Paragraph pProtoLabel = new Paragraph("PROTOCOLO", F_PROTO_LABEL);
        pProtoLabel.setAlignment(Element.ALIGN_RIGHT);
        right.addElement(pProtoLabel);

        String protocolo = safe(c.protocolo(),
                dados.empreendimento() != null ? dados.empreendimento().protocolo() : null);
        Paragraph pProtoVal = new Paragraph(protocolo, F_PROTO_VAL);
        pProtoVal.setAlignment(Element.ALIGN_RIGHT);
        pProtoVal.setSpacingAfter(2f);
        right.addElement(pProtoVal);

        String dataCalculo = c.calculadoEm() != null ? c.calculadoEm().format(DATA_HORA) : NAO_INFORMADO;
        Paragraph pData = new Paragraph("Calculado em: " + dataCalculo, F_HEADER_SUB);
        pData.setAlignment(Element.ALIGN_RIGHT);
        pData.setSpacingAfter(5f);
        right.addElement(pData);

        right.addElement(buildSeloBadge(c.seloConformidade()));

        banner.addCell(left);
        banner.addCell(right);
        doc.add(banner);
    }

    private static PdfPTable buildSeloBadge(String selo) {
        String label;
        Color bg;
        Color border;
        Color fg;
        if ("COM_ALERTAS".equals(selo)) {
            label = "SELO: COM ALERTAS";
            bg = WARN_BG;
            border = WARN_TEXT;
            fg = WARN_TEXT;
        } else if ("ATENDIMENTO_MT".equals(selo)) {
            label = "SELO: ATENDIMENTO MT";
            bg = ERR_BG;
            border = ERR_TEXT;
            fg = ERR_TEXT;
        } else {
            label = "SELO: CONFORME";
            bg = MINT_BG;
            border = GREEN_ACCENT;
            fg = GREEN_DEEP;
        }

        PdfPTable badge = new PdfPTable(1);
        badge.setWidthPercentage(78);
        badge.setHorizontalAlignment(Element.ALIGN_RIGHT);

        PdfPCell cell = new PdfPCell(new Phrase(label, new Font(Font.HELVETICA, 7.2f, Font.BOLD, fg)));
        cell.setBackgroundColor(bg);
        cell.setBorderColor(border);
        cell.setBorderWidth(1f);
        cell.setHorizontalAlignment(Element.ALIGN_CENTER);
        cell.setPaddingTop(3f);
        cell.setPaddingBottom(3.5f);
        cell.setPaddingLeft(6f);
        cell.setPaddingRight(6f);
        badge.addCell(cell);
        return badge;
    }

    // ---------------------------------------------------------------- Seção 1

    private static void renderSection1Identificacao(Document doc, PdfWriter writer, MemorialDados dados) throws DocumentException {
        ensureSpace(doc, writer, 130f);
        addSectionHeader(doc, "1. IDENTIFICAÇÃO DO EMPREENDIMENTO E RESPONSABILIDADE TÉCNICA");

        EmpreendimentoInfo emp = dados.empreendimento();
        Enquadramento enq = dados.calculo().enquadramento();

        PdfPTable table = new PdfPTable(4);
        table.setWidthPercentage(100);
        table.setWidths(new float[]{19f, 31f, 19f, 31f});
        table.setKeepTogether(true);
        table.setSpacingAfter(6f);

        String titulo = emp != null ? safe(emp.titulo()) : NAO_INFORMADO;
        String protocolo = safe(dados.calculo().protocolo(), emp != null ? emp.protocolo() : null);
        String municipioUf = emp != null ? safe(emp.municipioUf()) : NAO_INFORMADO;
        String cep = emp != null ? safe(emp.cep()) : NAO_INFORMADO;
        String endereco = emp != null ? safe(emp.enderecoCompleto()) : NAO_INFORMADO;
        String tipoSolicitacao = emp != null ? safe(emp.tipoSolicitacao()) : NAO_INFORMADO;
        String tipoEdificacao = formatTipoEdificacao(enq);
        String tensao = formatTensao(emp != null ? emp.tensaoFornecimento() : null, enq);
        String responsavel = emp != null ? safe(emp.responsavel()) : NAO_INFORMADO;
        String crea = emp != null ? safe(emp.crea()) : NAO_INFORMADO;

        addKvCell(table, "Empreendimento", titulo, true);
        addKvCell(table, "Protocolo", protocolo, true);
        addKvCell(table, "Município / UF", municipioUf, false);
        addKvCell(table, "CEP", cep, false);
        addKvCell(table, "Endereço", endereco, false);
        addKvCell(table, "Tipo de Solicitação", tipoSolicitacao, false);
        addKvCell(table, "Tipo de Edificação", tipoEdificacao, false);
        addKvCell(table, "Tensão Fornecimento", tensao, false);
        addKvCell(table, "Responsável Técnico", responsavel, false);
        addKvCell(table, "Registro (CREA/CFT)", crea, false);

        if (enq != null && enq.motivoEnquadramento() != null && !enq.motivoEnquadramento().isBlank()) {
            addKvSpanCell(table, "Enquadramento", sanitize(enq.motivoEnquadramento()) + ".", 3);
        }

        doc.add(table);
    }

    // ---------------------------------------------------------------- Seção 2

    private static void renderSection2Demandas(Document doc, PdfWriter writer, CalculoResponse c) throws DocumentException {
        ensureSpace(doc, writer, 170f);
        addSectionHeader(doc, "2. SÍNTESE EXECUTIVA DE DEMANDAS (kVA)");

        ResumoDemandas r = c.resumoDemandas();
        BigDecimal ded = r != null && r.ded() != null ? r.ded() : BigDecimal.ZERO;
        BigDecimal dqdg = r != null && r.dqdg() != null ? r.dqdg() : BigDecimal.ZERO;

        PdfPTable cards = new PdfPTable(3);
        cards.setWidthPercentage(100);
        cards.setWidths(new float[]{48.5f, 3f, 48.5f});
        cards.setKeepTogether(true);
        cards.setSpacingAfter(6f);

        cards.addCell(buildKpiCard(
                "Ded — DEMANDA TOTAL DA EDIFICAÇÃO",
                pt(ded) + " kVA",
                "Base da Entrada de Serviço (Drf + Ds + Dc + Dve + Dmbi)",
                MINT_BG, GREEN_ACCENT, GREEN_PRIMARY, F_CARD_VAL_DEEP));

        PdfPCell spacer = new PdfPCell();
        spacer.setBorder(Rectangle.NO_BORDER);
        cards.addCell(spacer);

        cards.addCell(buildKpiCard(
                "DQDG — DEMANDA DO QDG SEM INCÊNDIO",
                pt(dqdg) + " kVA",
                "Base do Barramento Geral (Ded - Dmbi; bomba a montante)",
                ZEBRA_BG, BORDER_TECH, GREEN_DEEP, F_CARD_VAL_PRIM));

        doc.add(cards);

        PdfPTable table = new PdfPTable(4);
        table.setWidthPercentage(100);
        table.setWidths(new float[]{9f, 59f, 17f, 15f});
        table.setHeaderRows(1);
        table.setKeepTogether(true);
        table.setSpacingAfter(6f);

        addTableHeaders(table,
                new String[]{"Sigla", "Parcela de Demanda e Significado Normativo", "Demanda (kVA)", "Part. (%)"},
                new int[]{Element.ALIGN_CENTER, Element.ALIGN_LEFT, Element.ALIGN_RIGHT, Element.ALIGN_RIGHT});

        addParcelaRow(table, "Drf",
                "Demanda Residencial Final — unidades com fatores Fc e Fr (DIS-NOR-030)",
                r != null ? r.drf() : null, ded, false);
        addParcelaRow(table, "Ds",
                "Demanda de Serviços e Áreas Comuns — ilum., TUGs, clima e motores (DIS-NOR-030)",
                r != null ? r.ds() : null, ded, true);
        addParcelaRow(table, "Dc",
                "Demanda Comercial — lojas, escritórios e espaços (DIS-NOR-030 Tab. 22)",
                r != null ? r.dc() : null, ded, false);
        addParcelaRow(table, "Dve",
                "Recarga de Veículos Elétricos — estações de recarga com FS (DIS-NOR-053)",
                r != null ? r.dve() : null, ded, true);
        addParcelaRow(table, "Dmbi",
                "Motobomba de Incêndio — derivada a montante da chave geral (DIS-NOR-053)",
                r != null ? r.dmbi() : null, ded, false);

        addTotalRow(table, "Ded", "Demanda Total da Edificação (Drf + Ds + Dc + Dve + Dmbi)",
                ded, ded.compareTo(BigDecimal.ZERO) > 0 ? "100,00%" : "0,00%");
        addTotalRow(table, "DQDG", "Demanda do Barramento Geral do QDG (Ded - Dmbi)",
                dqdg, pct(dqdg, ded));

        doc.add(table);
    }

    private static PdfPCell buildKpiCard(String title, String value, String desc,
                                         Color bg, Color border, Color topAccent, Font valFont) {
        PdfPCell card = new PdfPCell();
        card.setBackgroundColor(bg);
        card.setBorderColor(border);
        card.setBorderWidth(0.8f);
        card.setBorderColorTop(topAccent);
        card.setBorderWidthTop(2.5f);
        card.setPaddingTop(7f);
        card.setPaddingBottom(8f);
        card.setPaddingLeft(10f);
        card.setPaddingRight(10f);

        Paragraph pTitle = new Paragraph(title, F_CARD_LABEL);
        pTitle.setSpacingAfter(2f);
        card.addElement(pTitle);

        Paragraph pVal = new Paragraph(value, valFont);
        pVal.setLeading(19f);
        pVal.setSpacingAfter(2f);
        card.addElement(pVal);

        Paragraph pDesc = new Paragraph(desc, F_CARD_DESC);
        card.addElement(pDesc);
        return card;
    }

    private static void addParcelaRow(PdfPTable table, String sigla, String desc,
                                      BigDecimal val, BigDecimal ded, boolean zebra) {
        Color bg = zebra ? ZEBRA_BG : Color.WHITE;
        addStyledCell(table, sigla, F_TD_BOLD, Element.ALIGN_CENTER, bg);
        addStyledCell(table, desc, F_TD, Element.ALIGN_LEFT, bg);
        addStyledCell(table, pt(val) + " kVA", F_TD_BOLD, Element.ALIGN_RIGHT, bg);
        addStyledCell(table, pct(val, ded), F_TD, Element.ALIGN_RIGHT, bg);
    }

    private static void addTotalRow(PdfPTable table, String sigla, String desc,
                                    BigDecimal val, String pctText) {
        addStyledCell(table, sigla, F_TOTAL, Element.ALIGN_CENTER, MINT_BG);
        addStyledCell(table, desc, F_TOTAL, Element.ALIGN_LEFT, MINT_BG);
        addStyledCell(table, pt(val) + " kVA", F_TOTAL, Element.ALIGN_RIGHT, MINT_BG);
        addStyledCell(table, pctText, F_TOTAL, Element.ALIGN_RIGHT, MINT_BG);
    }

    // ---------------------------------------------------------------- Seção 3

    private static void renderSection3EntradaProtecao(Document doc, PdfWriter writer, CalculoResponse c) throws DocumentException {
        ensureSpace(doc, writer, 150f);
        addSectionHeader(doc, "3. DIMENSIONAMENTO DA ENTRADA DE SERVIÇO E PROTEÇÃO GERAL (DIS-NOR-053 ANEXO II)");

        Enquadramento enq = c.enquadramento();
        DimensionamentoEntrada ent = c.dimensionamentoEntrada();
        BarramentoQdg bar = c.barramentoQdg();

        PdfPTable table = new PdfPTable(3);
        table.setWidthPercentage(100);
        table.setWidths(new float[]{30f, 43f, 27f});
        table.setHeaderRows(1);
        table.setKeepTogether(true);
        table.setSpacingAfter(6f);

        addTableHeaders(table,
                new String[]{"Parâmetro Técnico", "Especificação Dimensionada", "Referência Normativa"},
                new int[]{Element.ALIGN_LEFT, Element.ALIGN_LEFT, Element.ALIGN_LEFT});

        String enqTexto = formatEnquadramentoResumo(enq);
        addRow3(table, "Enquadramento Normativo", enqTexto, "DIS-NOR-053 · Itens 6.2.4 / 6.2.6", false);

        if (ent != null) {
            String refEntrada = safe(ent.tabelaReferencia(), "DIS-NOR-053 Anexo II Tabela 2");
            String ipTexto = ent.correnteProjetoA() != null ? pt(ent.correnteProjetoA()) + " A" : NAO_INFORMADO;
            String disjuntorTexto = ent.disjuntorGeralA() != null
                    ? ent.disjuntorGeralA() + " A" + (ent.circuitos() != null && ent.circuitos() > 1
                    ? " (" + ent.circuitos() + " circuitos)" : " (1 circuito)")
                    : NAO_INFORMADO;
            String faseTexto = safe(ent.caboFaseMm2());
            String neutroTexto = safe(ent.caboNeutroMm2());
            String eletrodutoTexto = safe(ent.eletrodutoEntrada());

            addRow3(table, "Corrente de Projeto (Ip)", ipTexto, "Ip = DQDG / (raiz(3) x 380 V)", true);
            addRow3(table, "Disjuntor Geral", disjuntorTexto, refEntrada, false);
            addRow3(table, "Condutores de Fase", faseTexto, refEntrada, true);
            addRow3(table, "Condutor de Neutro", neutroTexto, refEntrada, false);
            addRow3(table, "Eletrodutos (PEAD / Aço)", eletrodutoTexto, refEntrada, true);
        } else {
            addRow3(table, "Entrada de Serviço BT", "Não aplicável ao regime selecionado", "DIS-NOR-053 Anexo II", true);
        }

        if (bar != null) {
            String secao = safe(bar.secao());
            if (!NAO_INFORMADO.equals(secao) && !secao.toLowerCase().contains("mm")) {
                secao = secao + " mm";
            }
            String cap = bar.capacidadeA() != null ? " (" + bar.capacidadeA() + " A nominais)" : "";
            addRow3(table, "Barramento de Cobre (QDG)", secao + cap,
                    safe(bar.tabelaReferencia(), "DIS-NOR-053 Anexo II Tabela 3"), false);
        }

        doc.add(table);
    }

    private static void addRow3(PdfPTable table, String param, String spec, String ref, boolean zebra) {
        Color bg = zebra ? ZEBRA_BG : Color.WHITE;
        addStyledCell(table, param, F_TD_BOLD, Element.ALIGN_LEFT, bg);
        addStyledCell(table, spec, F_TD, Element.ALIGN_LEFT, bg);
        addStyledCell(table, ref, F_NORM_REF, Element.ALIGN_LEFT, bg);
    }

    // ---------------------------------------------------------------- Seção 4

    private static void renderSection4Etapas(Document doc, PdfWriter writer, MemorialDados dados) throws DocumentException {
        boolean temTipologias = dados.tipologias() != null && !dados.tipologias().isEmpty();
        boolean temCargas = dados.cargasComuns() != null && !dados.cargasComuns().isEmpty();
        boolean temComercial = dados.espacosComerciais() != null && !dados.espacosComerciais().isEmpty();
        boolean temEspeciais = hasCargasEspeciais(dados.cargasEspeciais());

        if (!temTipologias && !temCargas && !temComercial && !temEspeciais) {
            return;
        }

        ensureSpace(doc, writer, 95f);
        addSectionHeader(doc, "4. RESUMO DAS CARGAS DECLARADAS NAS ETAPAS");

        if (temTipologias) {
            ensureSpace(doc, writer, 65f);
            addSubSectionTitle(doc, "Unidades Residenciais (Etapa Residencial)");
            PdfPTable t = new PdfPTable(4);
            t.setWidthPercentage(100);
            t.setWidths(new float[]{46f, 20f, 17f, 17f});
            t.setHeaderRows(1);
            t.setSpacingAfter(5f);
            addTableHeaders(t,
                    new String[]{"Tipologia Habitacional", "Área Útil (m²)", "Unidades", "Smart / Studio"},
                    new int[]{Element.ALIGN_LEFT, Element.ALIGN_RIGHT, Element.ALIGN_CENTER, Element.ALIGN_CENTER});

            boolean z = false;
            int idx = 1;
            for (TipologiaInfo tip : dados.tipologias()) {
                Color bg = z ? ZEBRA_BG : Color.WHITE;
                String nome = safe(tip.nome(), "Tipologia " + idx);
                addStyledCell(t, nome, F_TD, Element.ALIGN_LEFT, bg);
                addStyledCell(t, pt(tip.areaUtilM2()) + " m²", F_TD, Element.ALIGN_RIGHT, bg);
                addStyledCell(t, tip.quantidadeUnidades() != null ? String.valueOf(tip.quantidadeUnidades()) : "0",
                        F_TD_BOLD, Element.ALIGN_CENTER, bg);
                addStyledCell(t, tip.smartStudio() ? "Sim" : "Não", F_TD, Element.ALIGN_CENTER, bg);
                z = !z;
                idx++;
            }
            doc.add(t);
        }

        if (temCargas) {
            ensureSpace(doc, writer, 65f);
            addSubSectionTitle(doc, "Serviços e Áreas Comuns (Etapa Área Comum)");
            PdfPTable t = new PdfPTable(5);
            t.setWidthPercentage(100);
            t.setWidths(new float[]{21f, 38f, 9f, 15f, 17f});
            t.setHeaderRows(1);
            t.setSpacingAfter(5f);
            addTableHeaders(t,
                    new String[]{"Submódulo", "Equipamento / Descrição", "Qtd", "Potência Unit.", "FP / FD"},
                    new int[]{Element.ALIGN_LEFT, Element.ALIGN_LEFT, Element.ALIGN_CENTER, Element.ALIGN_RIGHT, Element.ALIGN_CENTER});

            boolean z = false;
            for (CargaComumInfo c : dados.cargasComuns()) {
                Color bg = z ? ZEBRA_BG : Color.WHITE;
                String descBase = safe(c.equipamento());
                if (c.reserva()) {
                    descBase = descBase + " [Reserva]";
                }
                addStyledCell(t, formatSubmodulo(c.submodulo()), F_TD_MUTED, Element.ALIGN_LEFT, bg);
                addStyledCell(t, descBase, F_TD, Element.ALIGN_LEFT, bg);
                addStyledCell(t, c.quantidade() != null ? String.valueOf(c.quantidade()) : "1",
                        F_TD, Element.ALIGN_CENTER, bg);
                addStyledCell(t, c.potenciaNominalKw() != null ? pt(c.potenciaNominalKw()) + " kW" : "-",
                        F_TD, Element.ALIGN_RIGHT, bg);
                String fp = c.fatorPotencia() != null ? pt(c.fatorPotencia()) : "-";
                String fd = c.fatorDemanda() != null ? pt(c.fatorDemanda()) : "-";
                addStyledCell(t, fp + " / " + fd, F_TD, Element.ALIGN_CENTER, bg);
                z = !z;
            }
            doc.add(t);
        }

        if (temComercial) {
            ensureSpace(doc, writer, 65f);
            addSubSectionTitle(doc, "Espaços Comerciais (Etapa Comercial)");
            PdfPTable t = new PdfPTable(5);
            t.setWidthPercentage(100);
            t.setWidths(new float[]{24f, 31f, 14f, 17f, 14f});
            t.setHeaderRows(1);
            t.setSpacingAfter(5f);
            addTableHeaders(t,
                    new String[]{"Identificação", "Atividade / Ocupação", "Área (m²)", "Carga Inst.", "FD"},
                    new int[]{Element.ALIGN_LEFT, Element.ALIGN_LEFT, Element.ALIGN_RIGHT, Element.ALIGN_RIGHT, Element.ALIGN_RIGHT});

            boolean z = false;
            for (ComercialInfo com : dados.espacosComerciais()) {
                Color bg = z ? ZEBRA_BG : Color.WHITE;
                addStyledCell(t, safe(com.identificacao()), F_TD_BOLD, Element.ALIGN_LEFT, bg);
                addStyledCell(t, safe(com.atividade()), F_TD, Element.ALIGN_LEFT, bg);
                addStyledCell(t, com.areaM2() != null ? pt(com.areaM2()) + " m²" : "-", F_TD, Element.ALIGN_RIGHT, bg);
                addStyledCell(t, com.potenciaInstaladaKw() != null ? pt(com.potenciaInstaladaKw()) + " kW" : "-",
                        F_TD, Element.ALIGN_RIGHT, bg);
                addStyledCell(t, com.fatorDemanda() != null ? pt(com.fatorDemanda()) : "-", F_TD, Element.ALIGN_RIGHT, bg);
                z = !z;
            }
            doc.add(t);
        }

        if (temEspeciais) {
            ensureSpace(doc, writer, 65f);
            addSubSectionTitle(doc, "Cargas Especiais (VE, Combate a Incêndio e Geração)");
            CargasEspeciaisInfo esp = dados.cargasEspeciais();
            PdfPTable t = new PdfPTable(3);
            t.setWidthPercentage(100);
            t.setWidths(new float[]{34f, 38f, 28f});
            t.setHeaderRows(1);
            t.setKeepTogether(true);
            t.setSpacingAfter(6f);
            addTableHeaders(t,
                    new String[]{"Sistema Especial", "Dados Declarados", "Observação Normativa"},
                    new int[]{Element.ALIGN_LEFT, Element.ALIGN_LEFT, Element.ALIGN_LEFT});

            boolean z = false;
            if (esp.qtdPontosVe() != null && esp.qtdPontosVe() > 0) {
                String potVe = esp.potenciaVeKw() != null ? pt(esp.potenciaVeKw()) + " kW/ponto" : "potência padrão";
                addRow3(t, "Recarga de Veículos Elétricos",
                        esp.qtdPontosVe() + " ponto(s) · " + potVe, "DIS-NOR-053 · Quadro 33", z);
                z = !z;
            }
            if (esp.potenciaBombaIncendioCv() != null && esp.potenciaBombaIncendioCv().compareTo(BigDecimal.ZERO) > 0) {
                String med = esp.medidorExclusivo() == null ? "Medidor exclusivo: não informado"
                        : (esp.medidorExclusivo() ? "Com medidor exclusivo" : "Sem medidor exclusivo");
                addRow3(t, "Motobomba de Incêndio",
                        pt(esp.potenciaBombaIncendioCv()) + " CV (" + med + ")",
                        "DIS-NOR-053 · Item 6.20.2", z);
                z = !z;
            }
            if (esp.potenciaSolarInversorKw() != null && esp.potenciaSolarInversorKw().compareTo(BigDecimal.ZERO) > 0) {
                addRow3(t, "Geração Solar Fotovoltaica",
                        "Inversor de " + pt(esp.potenciaSolarInversorKw()) + " kW",
                        "Informativo (sem abatimento de Demanda)", z);
            }
            doc.add(t);
        }
    }

    private static boolean hasCargasEspeciais(CargasEspeciaisInfo esp) {
        if (esp == null) return false;
        boolean ve = esp.qtdPontosVe() != null && esp.qtdPontosVe() > 0;
        boolean bomba = esp.potenciaBombaIncendioCv() != null && esp.potenciaBombaIncendioCv().compareTo(BigDecimal.ZERO) > 0;
        boolean solar = esp.potenciaSolarInversorKw() != null && esp.potenciaSolarInversorKw().compareTo(BigDecimal.ZERO) > 0;
        return ve || bomba || solar;
    }

    // ---------------------------------------------------------------- Seção 5

    private static void renderSection5Alertas(Document doc, PdfWriter writer, List<AlertaResponse> alertas) throws DocumentException {
        ensureSpace(doc, writer, 85f);
        addSectionHeader(doc, "5. ALERTAS E VERIFICAÇÕES NORMATIVAS");

        if (alertas == null || alertas.isEmpty()) {
            PdfPTable box = new PdfPTable(1);
            box.setWidthPercentage(100);
            box.setKeepTogether(true);
            box.setSpacingAfter(6f);

            PdfPCell cell = new PdfPCell();
            cell.setBackgroundColor(MINT_BG);
            cell.setBorderColor(GREEN_PRIMARY);
            cell.setBorderWidth(0.8f);
            cell.setBorderWidthLeft(3f);
            cell.setPadding(8f);

            Paragraph pHead = new Paragraph("CONFORMIDADE NORMATIVA VERIFICADA",
                    new Font(Font.HELVETICA, 8.5f, Font.BOLD, GREEN_DEEP));
            pHead.setSpacingAfter(2f);
            cell.addElement(pHead);

            Paragraph pBody = new Paragraph(
                    "Nenhuma não conformidade ou pendência normativa identificada para os parâmetros calculados.",
                    new Font(Font.HELVETICA, 8f, Font.NORMAL, TEXT_PRIMARY));
            cell.addElement(pBody);

            box.addCell(cell);
            doc.add(box);
            return;
        }

        PdfPTable table = new PdfPTable(2);
        table.setWidthPercentage(100);
        table.setWidths(new float[]{15f, 85f});
        table.setKeepTogether(true);
        table.setSpacingAfter(6f);

        for (AlertaResponse a : alertas) {
            String nivel = a.nivel() != null ? a.nivel().toUpperCase() : "ALERTA";
            Color bg;
            Color fg;
            if ("ERRO".equals(nivel)) {
                bg = ERR_BG;
                fg = ERR_TEXT;
            } else if ("INFO".equals(nivel)) {
                bg = MINT_BG;
                fg = GREEN_PRIMARY;
            } else {
                bg = WARN_BG;
                fg = WARN_TEXT;
            }

            PdfPCell badge = new PdfPCell(new Phrase(nivel, new Font(Font.HELVETICA, 7.5f, Font.BOLD, fg)));
            badge.setBackgroundColor(bg);
            badge.setBorderColor(fg);
            badge.setBorderWidth(0.7f);
            badge.setBorderWidthLeft(2.5f);
            badge.setHorizontalAlignment(Element.ALIGN_CENTER);
            badge.setVerticalAlignment(Element.ALIGN_MIDDLE);
            badge.setPadding(5f);

            PdfPCell msg = new PdfPCell();
            msg.setBackgroundColor(bg);
            msg.setBorderColor(fg);
            msg.setBorderWidth(0.7f);
            msg.setPadding(5f);
            msg.addElement(new Phrase(safe(a.mensagem()), new Font(Font.HELVETICA, 8f, Font.NORMAL, TEXT_PRIMARY)));

            table.addCell(badge);
            table.addCell(msg);
        }
        doc.add(table);
    }

    // ---------------------------------------------------------------- Seção 6

    private static void renderSection6Premissas(Document doc, PdfWriter writer, List<PremissaResponse> premissas) throws DocumentException {
        ensureSpace(doc, writer, 100f);
        addSectionHeader(doc, "6. PREMISSAS NORMATIVAS ADOTADAS");

        Paragraph lead = new Paragraph("Premissas adotadas no dimensionamento conforme critérios do NeoGuide:", F_TD_MUTED);
        lead.setSpacingAfter(3f);
        doc.add(lead);

        if (premissas == null || premissas.isEmpty()) {
            return;
        }

        PdfPTable table = new PdfPTable(3);
        table.setWidthPercentage(100);
        table.setWidths(new float[]{21f, 55f, 24f});
        table.setHeaderRows(1);
        table.setSpacingAfter(4f);

        addTableHeaders(table,
                new String[]{"Código", "Critério Técnico Adotado", "Referência Normativa"},
                new int[]{Element.ALIGN_LEFT, Element.ALIGN_LEFT, Element.ALIGN_LEFT});

        boolean z = false;
        for (PremissaResponse p : premissas) {
            Color bg = z ? ZEBRA_BG : Color.WHITE;
            addStyledCell(table, safe(p.codigo()), new Font(Font.HELVETICA, 7.2f, Font.BOLD, GREEN_DEEP), Element.ALIGN_LEFT, bg);
            addStyledCell(table, sanitize(p.texto()), F_TD, Element.ALIGN_LEFT, bg);
            addStyledCell(table, safe(p.referencia()), F_NORM_REF, Element.ALIGN_LEFT, bg);
            z = !z;
        }
        doc.add(table);
    }

    // ---------------------------------------------------------------- Auxiliares de Layout

    private static void ensureSpace(Document doc, PdfWriter writer, float minPoints) {
        float y = writer.getVerticalPosition(true);
        if (y - doc.bottomMargin() < minPoints) {
            doc.newPage();
        }
    }

    private static void addSectionHeader(Document doc, String title) throws DocumentException {
        PdfPTable bar = new PdfPTable(1);
        bar.setWidthPercentage(100);
        bar.setSpacingBefore(4f);
        bar.setSpacingAfter(4f);

        PdfPCell cell = new PdfPCell(new Phrase(sanitize(title), F_SECTION));
        cell.setBackgroundColor(MINT_BG);
        cell.setBorder(Rectangle.LEFT | Rectangle.BOTTOM);
        cell.setBorderColorLeft(GREEN_PRIMARY);
        cell.setBorderWidthLeft(3f);
        cell.setBorderColorBottom(BORDER_TECH);
        cell.setBorderWidthBottom(0.6f);
        cell.setPaddingTop(4.5f);
        cell.setPaddingBottom(4.5f);
        cell.setPaddingLeft(8f);
        cell.setPaddingRight(8f);
        bar.addCell(cell);
        doc.add(bar);
    }

    private static void addSubSectionTitle(Document doc, String title) throws DocumentException {
        Paragraph p = new Paragraph(sanitize(title), F_SUBSECTION);
        p.setSpacingBefore(2f);
        p.setSpacingAfter(2.5f);
        doc.add(p);
    }

    private static void addTableHeaders(PdfPTable table, String[] headers, int[] alignments) {
        for (int i = 0; i < headers.length; i++) {
            PdfPCell cell = new PdfPCell(new Phrase(sanitize(headers[i]), F_TH));
            cell.setBackgroundColor(GREEN_DEEP);
            cell.setBorderColor(GREEN_DEEP);
            cell.setBorderWidth(0.5f);
            cell.setHorizontalAlignment(alignments[i]);
            cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
            cell.setPaddingTop(4.5f);
            cell.setPaddingBottom(4.5f);
            cell.setPaddingLeft(5f);
            cell.setPaddingRight(5f);
            table.addCell(cell);
        }
    }

    private static void addStyledCell(PdfPTable table, String text, Font font, int align, Color bg) {
        PdfPCell cell = new PdfPCell(new Phrase(sanitize(text), font));
        cell.setBackgroundColor(bg);
        cell.setBorderColor(BORDER_TECH);
        cell.setBorderWidth(0.5f);
        cell.setHorizontalAlignment(align);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setPaddingTop(4f);
        cell.setPaddingBottom(4f);
        cell.setPaddingLeft(5f);
        cell.setPaddingRight(5f);
        table.addCell(cell);
    }

    private static void addKvCell(PdfPTable table, String key, String value, boolean highlightVal) {
        PdfPCell k = new PdfPCell(new Phrase(sanitize(key), F_KEY));
        k.setBackgroundColor(ZEBRA_BG);
        k.setBorderColor(BORDER_TECH);
        k.setBorderWidth(0.5f);
        k.setPadding(4.5f);
        k.setVerticalAlignment(Element.ALIGN_MIDDLE);
        table.addCell(k);

        PdfPCell v = new PdfPCell(new Phrase(sanitize(value), highlightVal ? F_VAL_BOLD : F_VAL));
        v.setBackgroundColor(Color.WHITE);
        v.setBorderColor(BORDER_TECH);
        v.setBorderWidth(0.5f);
        v.setPadding(4.5f);
        v.setVerticalAlignment(Element.ALIGN_MIDDLE);
        table.addCell(v);
    }

    private static void addKvSpanCell(PdfPTable table, String key, String value, int colSpan) {
        PdfPCell k = new PdfPCell(new Phrase(sanitize(key), F_KEY));
        k.setBackgroundColor(ZEBRA_BG);
        k.setBorderColor(BORDER_TECH);
        k.setBorderWidth(0.5f);
        k.setPadding(4.5f);
        k.setVerticalAlignment(Element.ALIGN_MIDDLE);
        table.addCell(k);

        PdfPCell v = new PdfPCell(new Phrase(sanitize(value), F_VAL));
        v.setBackgroundColor(Color.WHITE);
        v.setBorderColor(BORDER_TECH);
        v.setBorderWidth(0.5f);
        v.setPadding(4.5f);
        v.setColspan(colSpan);
        v.setVerticalAlignment(Element.ALIGN_MIDDLE);
        table.addCell(v);
    }

    // ---------------------------------------------------------------- Formatação e Sanitização

    private static String pt(BigDecimal valor) {
        if (valor == null) return "0,00";
        return valor.setScale(2, RoundingMode.HALF_UP).toPlainString().replace('.', ',');
    }

    private static String pct(BigDecimal parte, BigDecimal total) {
        if (parte == null || total == null || total.compareTo(BigDecimal.ZERO) <= 0) {
            return "0,00%";
        }
        BigDecimal p = parte.multiply(CEM).divide(total, 2, RoundingMode.HALF_UP);
        return p.toPlainString().replace('.', ',') + "%";
    }

    private static String safe(String value) {
        return (value == null || value.isBlank()) ? NAO_INFORMADO : sanitize(value.trim());
    }

    private static String safe(String primary, String fallback) {
        if (primary != null && !primary.isBlank()) return sanitize(primary.trim());
        if (fallback != null && !fallback.isBlank()) return sanitize(fallback.trim());
        return NAO_INFORMADO;
    }

    /** Garante compatibilidade com WinAnsi/Cp1252 para evitar glifos perdidos na fonte Helvetica Type1. */
    private static String sanitize(String texto) {
        if (texto == null) return "";
        StringBuilder sb = new StringBuilder(texto.length());
        for (int i = 0; i < texto.length(); i++) {
            char c = texto.charAt(i);
            if (c <= 255 || c == '\u2013' || c == '\u2014' || c == '\u2022') {
                sb.append(c);
            } else if (c == '\u2212') {
                sb.append('-');
            } else if (c == '\u2264') {
                sb.append("<=");
            } else if (c == '\u2265') {
                sb.append(">=");
            } else if (c == '\u2192') {
                sb.append("->");
            } else {
                sb.append('?');
            }
        }
        return sb.toString();
    }

    private static String formatTipoEdificacao(Enquadramento enq) {
        if (enq == null) return NAO_INFORMADO;
        String base = labelTipo(enq.tipoEdificacao());
        if (enq.tipoEnquadramento() != null && !enq.tipoEnquadramento().equals(enq.tipoEdificacao())) {
            return base + " (Enquadramento: " + labelTipo(enq.tipoEnquadramento()) + ")";
        }
        return base;
    }

    private static String labelTipo(String code) {
        if (code == null || code.isBlank()) return NAO_INFORMADO;
        try {
            return TipoEdificacao.valueOf(code).getDescricao();
        } catch (IllegalArgumentException ex) {
            return code;
        }
    }

    private static String formatTensao(String tensao, Enquadramento enq) {
        String raw = tensao;
        if ((raw == null || raw.isBlank()) && enq != null) {
            raw = enq.tipoFornecimento();
        }
        if (raw == null || raw.isBlank()) return NAO_INFORMADO;
        if (raw.contains("380")) return "380/220 V (Trifásico BT)";
        if (raw.contains("220") && raw.contains("127")) return "220/127 V (Trifásico BT)";
        if ("MT".equalsIgnoreCase(raw)) return "Média Tensão (13,8 kV)";
        return raw;
    }

    private static String formatEnquadramentoResumo(Enquadramento enq) {
        if (enq == null) return NAO_INFORMADO;
        String tensao = "MT".equals(enq.tipoFornecimento()) ? "Média Tensão" : "Baixa Tensão 380/220 V";
        String limite = enq.limiteKva() != null ? " — Limite BT: " + pt(enq.limiteKva()) + " kVA" : "";
        String tipo = enq.tipoEnquadramento() != null ? " (" + labelTipo(enq.tipoEnquadramento()) + ")" : "";
        return tensao + limite + tipo;
    }

    private static String formatSubmodulo(String submodulo) {
        if (submodulo == null || submodulo.isBlank()) return "Área Comum";
        return switch (submodulo) {
            case "ILUMINACAO_TUG" -> "Ilum. / TUG";
            case "CLIMATIZACAO" -> "Climatização";
            case "MOTORES" -> "Motores / Bombas";
            case "COCCAO" -> "Cocção";
            case "AQUECIMENTO" -> "Aquecimento";
            default -> submodulo;
        };
    }

    // ---------------------------------------------------------------- Rodapé Paginado

    private static final class MemorialFooterEvent extends PdfPageEventHelper {
        private final String protocolo;
        private final Font footerFont = new Font(Font.HELVETICA, 7.5f, Font.NORMAL, TEXT_SECONDARY);
        private PdfTemplate totalPagesTemplate;
        private BaseFont baseFont;

        private MemorialFooterEvent(String protocolo) {
            this.protocolo = safe(protocolo);
        }

        @Override
        public void onOpenDocument(PdfWriter writer, Document document) {
            totalPagesTemplate = writer.getDirectContent().createTemplate(24, 14);
            baseFont = footerFont.getCalculatedBaseFont(true);
        }

        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            PdfContentByte cb = writer.getDirectContent();
            float lineY = document.bottom() - 10f;
            float textY = document.bottom() - 21f;

            cb.saveState();
            cb.setColorStroke(BORDER_TECH);
            cb.setLineWidth(0.7f);
            cb.moveTo(document.left(), lineY);
            cb.lineTo(document.right(), lineY);
            cb.stroke();
            cb.restoreState();

            ColumnText.showTextAligned(cb, Element.ALIGN_LEFT,
                    new Phrase("Protocolo: " + protocolo, footerFont),
                    document.left(), textY, 0);

            float centerX = (document.left() + document.right()) / 2f;
            ColumnText.showTextAligned(cb, Element.ALIGN_CENTER,
                    new Phrase("Gerado pelo NeoGuide", footerFont),
                    centerX, textY, 0);

            String pageText = "Página " + writer.getPageNumber() + " de ";
            float anchorX = document.right() - 6f;
            ColumnText.showTextAligned(cb, Element.ALIGN_RIGHT,
                    new Phrase(pageText, footerFont),
                    anchorX, textY, 0);
            cb.addTemplate(totalPagesTemplate, anchorX + 1.5f, textY);
        }

        @Override
        public void onCloseDocument(PdfWriter writer, Document document) {
            totalPagesTemplate.beginText();
            totalPagesTemplate.setFontAndSize(baseFont, 7.5f);
            totalPagesTemplate.setColorFill(TEXT_SECONDARY);
            totalPagesTemplate.setTextMatrix(0, 0);
            totalPagesTemplate.showText(String.valueOf(writer.getPageNumber() - 1));
            totalPagesTemplate.endText();
        }
    }

    // ---------------------------------------------------------------- DTOs do Renderizador

    public record MemorialDados(
            EmpreendimentoInfo empreendimento,
            CalculoResponse calculo,
            List<TipologiaInfo> tipologias,
            List<CargaComumInfo> cargasComuns,
            List<ComercialInfo> espacosComerciais,
            CargasEspeciaisInfo cargasEspeciais,
            List<PremissaResponse> premissas
    ) {
        public MemorialDados {
            tipologias = tipologias != null ? List.copyOf(tipologias) : List.of();
            cargasComuns = cargasComuns != null ? List.copyOf(cargasComuns) : List.of();
            espacosComerciais = espacosComerciais != null ? List.copyOf(espacosComerciais) : List.of();
            premissas = premissas != null ? List.copyOf(premissas) : List.of();
        }
    }

    public record EmpreendimentoInfo(
            String protocolo,
            String titulo,
            String municipioUf,
            String cep,
            String enderecoCompleto,
            String tipoSolicitacao,
            String tensaoFornecimento,
            String responsavel,
            String crea
    ) {
    }

    public record TipologiaInfo(
            String nome,
            BigDecimal areaUtilM2,
            Integer quantidadeUnidades,
            boolean smartStudio
    ) {
    }

    public record CargaComumInfo(
            String submodulo,
            String equipamento,
            Integer quantidade,
            BigDecimal potenciaNominalKw,
            BigDecimal fatorPotencia,
            BigDecimal fatorDemanda,
            boolean reserva
    ) {
    }

    public record ComercialInfo(
            String identificacao,
            String atividade,
            BigDecimal areaM2,
            BigDecimal potenciaInstaladaKw,
            BigDecimal fatorDemanda
    ) {
    }

    public record CargasEspeciaisInfo(
            Integer qtdPontosVe,
            BigDecimal potenciaVeKw,
            BigDecimal potenciaBombaIncendioCv,
            BigDecimal potenciaSolarInversorKw,
            Boolean medidorExclusivo
    ) {
    }
}
