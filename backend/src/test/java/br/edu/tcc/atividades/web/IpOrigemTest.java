package br.edu.tcc.atividades.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class IpOrigemTest {

    @Test
    void de_comXForwardedFor_deveUsarOPrimeiroIpSemEspacos() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.1");
        request.addHeader("X-Forwarded-For", " 203.0.113.7 , 198.51.100.2");

        assertThat(IpOrigem.de(request)).isEqualTo("203.0.113.7");
    }

    @Test
    void de_semXForwardedFor_deveUsarOEnderecoRemoto() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.1");

        assertThat(IpOrigem.de(request)).isEqualTo("10.0.0.1");
    }

    @Test
    void de_comXForwardedForEmBranco_deveUsarOEnderecoRemoto() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.1");
        request.addHeader("X-Forwarded-For", "  ");

        assertThat(IpOrigem.de(request)).isEqualTo("10.0.0.1");
    }
}
