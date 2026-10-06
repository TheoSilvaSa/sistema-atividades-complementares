package br.edu.tcc.atividades.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import br.edu.tcc.atividades.domain.enums.SituacaoAluno;
import br.edu.tcc.atividades.dto.response.AlunoResumoResponse;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AlunoListagemService {

    private final UsuarioRepository usuarioRepository;

    @Transactional(readOnly = true)
    public Page<AlunoResumoResponse> listar(String termoBusca, SituacaoAluno situacao, Pageable pageable) {
        String termoFiltro = StringUtils.hasText(termoBusca) ? termoBusca.trim() : null;
        Boolean apto = situacao == null ? null : situacao == SituacaoAluno.APTO;
        Pageable paginaSemOrdenacao = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());

        return usuarioRepository.listarAlunosComHorasAprovadas(termoFiltro, apto, paginaSemOrdenacao);
    }
}
