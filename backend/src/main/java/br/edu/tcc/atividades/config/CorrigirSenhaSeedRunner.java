package br.edu.tcc.atividades.config;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Diagnostica e corrige um hash de senha de usuário de desenvolvimento que não confere
 * com o PasswordEncoder registrado no contexto Spring (ex.: hash colado manualmente no banco
 * que não corresponde de fato à senha em texto puro esperada).
 *
 * Só roda com o profile "fix-password" ativo — nunca em dev/prod normais — e só atua sobre
 * o usuário indicado por app.dev.seed-user-email, nunca em massa.
 */
@Component
@Profile("fix-password")
@RequiredArgsConstructor
@Slf4j
public class CorrigirSenhaSeedRunner implements CommandLineRunner {

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.dev.seed-user-emails:aluno@teste.com,coordenador@teste.com}")
    private List<String> emailsSeed;

    @Value("${app.dev.seed-user-senha:senha123}")
    private String senhaSeed;

    @Override
    public void run(String... args) {
        for (String email : emailsSeed) {
            usuarioRepository.findByEmail(email.trim()).ifPresentOrElse(this::verificarECorrigir,
                () -> log.warn("[fix-password] Nenhum usuário encontrado com e-mail '{}'.", email));
        }
    }

    private void verificarECorrigir(Usuario usuario) {
        String email = usuario.getEmail();
        String hashAtual = usuario.getSenhaHash();
        boolean confere = passwordEncoder.matches(senhaSeed, hashAtual);

        if (confere) {
            log.info("[fix-password] O hash de '{}' já confere com a senha '{}'. Nenhuma alteração necessária.",
                email, senhaSeed);
            return;
        }

        log.warn("[fix-password] O hash de '{}' NÃO confere com a senha '{}' usando o PasswordEncoder do contexto "
            + "(hash atual: {}). Gerando um novo hash e atualizando o registro...", email, senhaSeed, hashAtual);

        String novoHash = passwordEncoder.encode(senhaSeed);
        usuario.setSenhaHash(novoHash);
        usuarioRepository.save(usuario);

        log.warn("[fix-password] Hash de '{}' atualizado com sucesso. Novo hash: {}", email, novoHash);
    }
}
