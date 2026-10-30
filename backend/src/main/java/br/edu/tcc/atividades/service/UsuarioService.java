package br.edu.tcc.atividades.service;

import java.nio.charset.StandardCharsets;
import java.time.Clock;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.AcaoUsuario;
import br.edu.tcc.atividades.dto.request.AlterarSenhaRequest;
import br.edu.tcc.atividades.dto.response.TokenResponse;
import br.edu.tcc.atividades.exception.RecursoNaoEncontradoException;
import br.edu.tcc.atividades.exception.RegraNegocioException;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.security.JwtTokenProvider;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class UsuarioService {

    /** Limite do BCrypt: o encoder recusa senhas com mais de 72 bytes. */
    private static final int MAXIMO_BYTES_SENHA = 72;

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final LogUsuarioService logUsuarioService;
    private final JwtTokenProvider jwtTokenProvider;
    private final Clock clock;

    /**
     * A troca invalida todas as sessões do usuário, inclusive a que fez o pedido. Por isso devolve um token novo,
     * emitido depois do instante gravado: o mesmo relógio da JVM garante que ele não cai antes desse instante.
     */
    @Transactional
    public TokenResponse alterarSenha(String email, AlterarSenhaRequest request, String ipOrigem) {
        Usuario usuario = usuarioRepository.findByEmail(email)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário não encontrado."));

        if (!passwordEncoder.matches(request.senhaAtual(), usuario.getSenhaHash())) {
            throw new RegraNegocioException("Senha atual incorreta.");
        }
        if (passwordEncoder.matches(request.novaSenha(), usuario.getSenhaHash())) {
            throw new RegraNegocioException("A nova senha deve ser diferente da atual.");
        }
        if (request.novaSenha().getBytes(StandardCharsets.UTF_8).length > MAXIMO_BYTES_SENHA) {
            throw new RegraNegocioException("Nova senha muito longa. Use menos caracteres acentuados ou especiais.");
        }

        usuario.setSenhaHash(passwordEncoder.encode(request.novaSenha()));
        usuario.setDeveTrocarSenha(false);
        usuario.setSessoesInvalidadasEm(clock.instant());
        logUsuarioService.registrar(usuario, usuario, AcaoUsuario.SENHA_ALTERADA, ipOrigem);

        return TokenResponse.bearer(jwtTokenProvider.gerarToken(usuario.getEmail(), usuario.getRole()),
            jwtTokenProvider.getExpirationMs(), false);
    }
}
