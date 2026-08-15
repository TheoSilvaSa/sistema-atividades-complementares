package br.edu.tcc.atividades.service;

import br.edu.tcc.atividades.domain.entity.Protocolo;
import br.edu.tcc.atividades.dto.response.ProtocoloResponse;

final class ProtocoloMapper {

    private ProtocoloMapper() {
    }

    static ProtocoloResponse toResponse(Protocolo protocolo) {
        return new ProtocoloResponse(
            protocolo.getId(),
            protocolo.getCategoria().getNome(),
            protocolo.getStatus(),
            protocolo.getMotivoRevisao(),
            protocolo.getCargaHorariaDeclarada(),
            protocolo.getCargaHorariaAproveitada(),
            protocolo.getJustificativaDecisao(),
            protocolo.getDataEnvio(),
            protocolo.getDataAtualizacao());
    }
}
