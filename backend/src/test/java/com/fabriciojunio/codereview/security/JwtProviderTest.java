package com.fabriciojunio.codereview.security;

import com.nimbusds.jose.CompressionAlgorithm;
import com.nimbusds.jose.EncryptionMethod;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWEAlgorithm;
import com.nimbusds.jose.JWEHeader;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.DirectEncrypter;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.EncryptedJWT;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Base64;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Teste do emissor de token.
 *
 * O que importa aqui não é o caminho feliz, é o caminho do atacante:
 * token adulterado, assinado com outra chave, expirado ou vazio precisam
 * ser recusados. Um validateToken que devolve true por engano abre o
 * sistema inteiro.
 */
@DisplayName("JwtProvider")
class JwtProviderTest {

    private static final String SEGREDO =
            Base64.getEncoder().encodeToString(
                    "chave-de-teste-com-pelo-menos-256-bits-de-tamanho!!".getBytes());

    private static final String OUTRO_SEGREDO =
            Base64.getEncoder().encodeToString(
                    "outra-chave-completamente-diferente-mas-do-tamanho".getBytes());

    private final JwtProvider provider = new JwtProvider(SEGREDO, 3_600_000L);

    @Test
    @DisplayName("gera token que ele mesmo valida e cujo dono é recuperável")
    void gera_e_le_o_proprio_token() {
        String token = provider.generateToken("maria@empresa.com");

        assertThat(token).isNotBlank();
        assertThat(provider.validateToken(token)).isTrue();
        assertThat(provider.extractEmail(token)).isEqualTo("maria@empresa.com");
    }

    @Test
    @DisplayName("recusa token assinado com outra chave")
    void recusa_assinatura_de_outra_chave() throws JOSEException {
        String forjado = assinado(JWSAlgorithm.HS256, OUTRO_SEGREDO, claimsValidas());

        assertThat(provider.validateToken(forjado)).isFalse();
    }

    @Test
    @DisplayName("recusa token sem assinatura (alg none)")
    void recusa_token_sem_assinatura() {
        assertThat(provider.validateToken(new PlainJWT(claimsValidas()).serialize())).isFalse();
    }

    @Test
    @DisplayName("recusa outro algoritmo mesmo com a chave certa")
    void recusa_outro_algoritmo() throws JOSEException {
        String comHs384 = assinado(JWSAlgorithm.HS384, SEGREDO, claimsValidas());

        assertThat(provider.validateToken(comHs384)).isFalse();
    }

    @Test
    @DisplayName("recusa token cifrado e comprimido, mesmo com a chave certa")
    void recusa_token_cifrado() throws JOSEException {
        byte[] chave = Arrays.copyOf(Base64.getDecoder().decode(SEGREDO), 32);
        var cifrado = new EncryptedJWT(
                new JWEHeader.Builder(JWEAlgorithm.DIR, EncryptionMethod.A256GCM)
                        .compressionAlgorithm(CompressionAlgorithm.DEF).build(),
                claimsValidas());
        cifrado.encrypt(new DirectEncrypter(chave));

        assertThat(provider.validateToken(cifrado.serialize())).isFalse();
    }

    @Test
    @DisplayName("recusa token assinado, mas sem validade ou sem dono")
    void recusa_token_sem_campos_obrigatorios() throws JOSEException {
        var semValidade = new JWTClaimsSet.Builder().subject("maria@empresa.com").build();
        var semDono = new JWTClaimsSet.Builder().expirationTime(daquiAUmMinuto()).build();

        assertThat(provider.validateToken(assinado(JWSAlgorithm.HS256, SEGREDO, semValidade))).isFalse();
        assertThat(provider.validateToken(assinado(JWSAlgorithm.HS256, SEGREDO, semDono))).isFalse();
    }

    @Test
    @DisplayName("não sobe com chave menor que 256 bits")
    void recusa_chave_curta() {
        String curta = Base64.getEncoder().encodeToString("curta".getBytes());

        assertThatThrownBy(() -> new JwtProvider(curta, 1_000L)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("recusa token com o payload adulterado")
    void recusa_payload_adulterado() {
        String token = provider.generateToken("maria@empresa.com");
        String[] partes = token.split("\\.");

        String payloadAdulterado = Base64.getUrlEncoder().withoutPadding().encodeToString(
                "{\"sub\":\"admin@empresa.com\"}".getBytes());
        String adulterado = partes[0] + "." + payloadAdulterado + "." + partes[2];

        assertThat(provider.validateToken(adulterado)).isFalse();
    }

    @Test
    @DisplayName("recusa token expirado")
    void recusa_token_expirado() {
        JwtProvider jaNasceuVencido = new JwtProvider(SEGREDO, -1_000L);
        String token = jaNasceuVencido.generateToken("maria@empresa.com");

        assertThat(jaNasceuVencido.validateToken(token)).isFalse();
    }

    @Test
    @DisplayName("recusa lixo, texto vazio e nulo sem explodir")
    void recusa_entrada_invalida() {
        assertThat(provider.validateToken("isso nao e um jwt")).isFalse();
        assertThat(provider.validateToken("")).isFalse();
        assertThat(provider.validateToken(null)).isFalse();
        assertThat(provider.validateToken("a.b.c")).isFalse();
    }

    @Test
    @DisplayName("extractEmail estoura em token inválido, em vez de devolver nulo")
    void extract_email_falha_alto() {
        assertThatThrownBy(() -> provider.extractEmail("token.invalido.aqui"))
                .isInstanceOf(RuntimeException.class);
    }

    @Test
    @DisplayName("dois tokens do mesmo dono continuam válidos")
    void tokens_do_mesmo_dono_sao_validos() {
        String primeiro = provider.generateToken("maria@empresa.com");
        String segundo = provider.generateToken("maria@empresa.com");

        assertThat(provider.validateToken(primeiro)).isTrue();
        assertThat(provider.validateToken(segundo)).isTrue();
        assertThat(provider.extractEmail(segundo)).isEqualTo("maria@empresa.com");
    }

    private static Date daquiAUmMinuto() {
        return new Date(System.currentTimeMillis() + 60_000);
    }

    private static JWTClaimsSet claimsValidas() {
        return new JWTClaimsSet.Builder().subject("atacante@fora.com").expirationTime(daquiAUmMinuto()).build();
    }

    private static String assinado(JWSAlgorithm algoritmo, String segredo, JWTClaimsSet claims)
            throws JOSEException {
        var token = new SignedJWT(new JWSHeader(algoritmo), claims);
        token.sign(new MACSigner(Base64.getDecoder().decode(segredo)));
        return token.serialize();
    }
}
