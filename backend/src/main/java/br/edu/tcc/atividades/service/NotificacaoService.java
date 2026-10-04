package br.edu.tcc.atividades.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import br.edu.tcc.atividades.domain.entity.Notificacao;
import br.edu.tcc.atividades.domain.entity.Protocolo;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.MotivoRevisao;
import br.edu.tcc.atividades.domain.enums.StatusPreliminarSugestao;
import br.edu.tcc.atividades.domain.enums.TipoNotificacao;
import br.edu.tcc.atividades.dto.response.ContagemNotificacoesResponse;
import br.edu.tcc.atividades.dto.response.MarcacaoNotificacoesResponse;
import br.edu.tcc.atividades.dto.response.NotificacaoResponse;
import br.edu.tcc.atividades.exception.RecursoNaoEncontradoException;
import br.edu.tcc.atividades.repository.NotificacaoRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;

/**
 * Notificações ao aluno (RF14). Os métodos de geração exigem uma transação já aberta
 * (Propagation.MANDATORY): a notificação só existe se a mudança de status do protocolo
 * for confirmada, e vice-versa.
 */
@Service
@RequiredArgsConstructor
public class NotificacaoService {

    private final NotificacaoRepository notificacaoRepository;
    private final UsuarioRepository usuarioRepository;

    @Transactional(propagation = Propagation.MANDATORY)
    public void notificarRevisaoNecessaria(Protocolo protocolo) {
        String categoria = protocolo.getCategoria().getNome();
        String mensagem = protocolo.getMotivoRevisao() == MotivoRevisao.DIVERGENCIA_DADOS_ALUNO
            ? "O nome que consta no seu certificado da categoria " + categoria
                + " não confere com o seu cadastro. A coordenação vai verificar o documento."
            : "Seu certificado da categoria " + categoria + " será analisado manualmente pela coordenação.";

        salvar(protocolo, TipoNotificacao.REVISAO_NECESSARIA, "Certificado em análise manual", mensagem);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void notificarAprovacao(Protocolo protocolo, StatusPreliminarSugestao statusPreliminar) {
        String categoria = protocolo.getCategoria().getNome();
        BigDecimal horas = protocolo.getCargaHorariaAproveitada() == null
            ? BigDecimal.ZERO
            : protocolo.getCargaHorariaAproveitada().setScale(0, RoundingMode.FLOOR);

        if (horas.signum() > 0) {
            salvar(protocolo, TipoNotificacao.APROVADO, "Certificado aprovado",
                "Seu certificado da categoria " + categoria + " foi aprovado com " + horas.toPlainString() + " h aproveitadas.");
        } else {
            salvar(protocolo, TipoNotificacao.APROVADO, "Certificado registrado",
                mensagemRegistroSemHoras(categoria, statusPreliminar));
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void notificarRejeicao(Protocolo protocolo) {
        String mensagem = "Seu certificado da categoria " + protocolo.getCategoria().getNome()
            + " foi rejeitado. Justificativa: " + protocolo.getJustificativaDecisao();

        salvar(protocolo, TipoNotificacao.REJEITADO, "Certificado rejeitado", mensagem);
    }

    @Transactional(readOnly = true)
    public List<NotificacaoResponse> listarRecentes(String emailAluno, int limite) {
        Usuario aluno = buscarUsuario(emailAluno);
        return notificacaoRepository.findByUsuarioIdOrderByDataCriacaoDescIdDesc(aluno.getId(), Limit.of(limite)).stream()
            .map(this::toResponse)
            .toList();
    }

    @Transactional(readOnly = true)
    public ContagemNotificacoesResponse contarNaoLidas(String emailAluno) {
        Usuario aluno = buscarUsuario(emailAluno);
        return new ContagemNotificacoesResponse(notificacaoRepository.countByUsuarioIdAndLidaFalse(aluno.getId()));
    }

    @Transactional
    public void marcarComoLida(Long notificacaoId, String emailAluno) {
        Usuario aluno = buscarUsuario(emailAluno);
        Notificacao notificacao = notificacaoRepository.findByIdAndUsuarioId(notificacaoId, aluno.getId())
            .orElseThrow(() -> new RecursoNaoEncontradoException("Notificação não encontrada: id=" + notificacaoId));
        notificacao.marcarComoLida(Instant.now());
    }

    @Transactional
    public MarcacaoNotificacoesResponse marcarTodasComoLidas(String emailAluno) {
        Usuario aluno = buscarUsuario(emailAluno);
        return new MarcacaoNotificacoesResponse(notificacaoRepository.marcarTodasComoLidas(aluno.getId(), Instant.now()));
    }

    private String mensagemRegistroSemHoras(String categoria, StatusPreliminarSugestao statusPreliminar) {
        return switch (statusPreliminar) {
            case CARGA_CURRICULAR_ATINGIDA -> "Seu certificado da categoria " + categoria
                + " foi registrado. Você já completou a carga horária exigida, então ele não gerou horas adicionais.";
            case TETO_CATEGORIA_EXCEDIDO -> "Seu certificado da categoria " + categoria
                + " foi registrado, mas o limite de horas dessa categoria já foi atingido, então ele não gerou horas adicionais.";
            case ABAIXO_DO_MINIMO_EXIGIDO -> "Seu certificado da categoria " + categoria
                + " foi registrado, mas a carga horária está abaixo do mínimo exigido para essa categoria.";
            case SUGERIDO_APROVADO -> "Seu certificado da categoria " + categoria
                + " foi registrado, mas a carga horária aproveitável ficou abaixo de 1 hora e frações de hora não são computadas.";
        };
    }

    private void salvar(Protocolo protocolo, TipoNotificacao tipo, String titulo, String mensagem) {
        notificacaoRepository.save(Notificacao.builder()
            .usuario(protocolo.getAluno())
            .protocolo(protocolo)
            .tipo(tipo)
            .titulo(titulo)
            .mensagem(mensagem)
            .build());
    }

    private NotificacaoResponse toResponse(Notificacao notificacao) {
        return new NotificacaoResponse(
            notificacao.getId(),
            notificacao.getProtocolo().getId(),
            notificacao.getTipo(),
            notificacao.getTitulo(),
            notificacao.getMensagem(),
            notificacao.isLida(),
            notificacao.getDataCriacao());
    }

    private Usuario buscarUsuario(String email) {
        return usuarioRepository.findByEmail(email)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário não encontrado: " + email));
    }
}
