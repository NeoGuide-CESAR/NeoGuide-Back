package neoguide.project.service;

import neoguide.project.dto.CepResponse;
import neoguide.project.dto.ViaCepResponse;
import neoguide.project.exception.BusinessException;
import neoguide.project.exception.ResourceNotFoundException;
import neoguide.project.exception.ValidationException;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Map;

@Service
public class CepService {

    private static final String VIACEP_URL = "https://viacep.com.br/ws/{cep}/json/";

    private final RestClient restClient;

    public CepService(RestClient restClient) {
        this.restClient = restClient;
    }

    public CepResponse consultarCep(String rawCep) {
        if (rawCep == null || rawCep.isBlank()) {
            throw new ValidationException(Map.of("cep", "O CEP é obrigatório"));
        }

        String sanitized = rawCep.replaceAll("\\D", "");
        if (sanitized.length() != 8) {
            throw new ValidationException(Map.of("cep", "CEP inválido: deve conter 8 dígitos numéricos"));
        }

        ViaCepResponse viaCepResponse;
        try {
            viaCepResponse = restClient.get()
                    .uri(VIACEP_URL, sanitized)
                    .retrieve()
                    .body(ViaCepResponse.class);
        } catch (RestClientException ex) {
            throw new BusinessException("Serviço de consulta de CEP temporariamente indisponível: " + ex.getMessage());
        }

        if (viaCepResponse == null || Boolean.TRUE.equals(viaCepResponse.getErro())) {
            throw new ResourceNotFoundException("CEP não encontrado: " + rawCep);
        }

        String uf = viaCepResponse.getUf();
        String cidade = viaCepResponse.getLocalidade() != null ? viaCepResponse.getLocalidade() : "";
        boolean atendidoNeoenergia = isAtendidoNeoenergia(uf, cidade);

        String cepFormatado = viaCepResponse.getCep() != null ? viaCepResponse.getCep() : sanitized;
        String logradouro = viaCepResponse.getLogradouro() != null ? viaCepResponse.getLogradouro() : "";
        String bairro = viaCepResponse.getBairro() != null ? viaCepResponse.getBairro() : "";
        String ufFormatada = uf != null ? uf.trim().toUpperCase(Locale.ROOT) : "";

        return new CepResponse(cepFormatado, logradouro, bairro, cidade, ufFormatada, atendidoNeoenergia);
    }

    private boolean isAtendidoNeoenergia(String uf, String localidade) {
        if (uf == null) {
            return false;
        }
        String ufNormalizada = uf.trim();
        if (ufNormalizada.equalsIgnoreCase("PE")) {
            return true;
        }
        // Pedras de Fogo-PB integra a área de concessão da Neoenergia Pernambuco (ANEEL)
        return ufNormalizada.equalsIgnoreCase("PB")
                && "pedras de fogo".equals(normalizarTexto(localidade));
    }

    private String normalizarTexto(String texto) {
        if (texto == null) {
            return "";
        }
        String semAcentos = Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        return semAcentos.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
}
