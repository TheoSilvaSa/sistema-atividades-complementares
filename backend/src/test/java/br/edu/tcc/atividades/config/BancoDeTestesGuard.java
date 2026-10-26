package br.edu.tcc.atividades.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;

public class BancoDeTestesGuard implements EnvironmentPostProcessor, Ordered {

    static final String SUFIXO_OBRIGATORIO = "_test";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        String url = environment.getProperty("spring.datasource.url");
        if (url != null) {
            validar(url);
        }
    }

    static void validar(String url) {
        String banco = nomeDoBanco(url);
        if (!banco.endsWith(SUFIXO_OBRIGATORIO)) {
            throw new IllegalStateException(
                    "A suíte de testes só roda em banco cujo nome termina em \"" + SUFIXO_OBRIGATORIO
                            + "\", mas o datasource aponta para \"" + banco + "\" (" + url + "). "
                            + "Confira o perfil test (ele deve vir por último em @ActiveProfiles) "
                            + "e a variável TEST_DB_NAME.");
        }
    }

    static String nomeDoBanco(String url) {
        String semParametros = url.split("[?;]", 2)[0];
        return semParametros.substring(semParametros.lastIndexOf('/') + 1);
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
