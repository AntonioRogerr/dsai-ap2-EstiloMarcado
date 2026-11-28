package br.ufpa.dsai.estilomarcado.versao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Properties;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationInfoService;
import org.flywaydb.core.api.MigrationState;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;

class VersaoServiceTest {

    @Test
    void informaCommitDataDoBuildEMaiorVersaoAplicada() {
        VersaoService service = new VersaoService("efa50b9c2b1d", build("2026-11-28T15:04:05Z"),
                flyway(aplicada("1"), aplicada("18"), aplicada("9")));

        assertEquals(new VersaoService.Versao("efa50b9c2b1d", "2026-11-28T15:04:05Z", "18"), service.atual());
    }

    @Test
    void commitAusenteOuEmBrancoViraDesconhecido() {
        assertEquals("desconhecido", new VersaoService(null, semBuild(), flyway()).atual().commit());
        assertEquals("desconhecido", new VersaoService("  ", semBuild(), flyway()).atual().commit());
        assertEquals("abc1234", new VersaoService(" abc1234\n", semBuild(), flyway()).atual().commit());
    }

    @Test
    void semInformacaoDeBuildADataFicaNula() {
        assertNull(new VersaoService("abc1234", semBuild(), flyway(aplicada("18"))).atual().dataBuild());
    }

    @Test
    void foraDeOrdemOSchemaEAMaiorVersaoENaoAUltimaAplicada() {
        // V200 aplicada antes de V101: a ordem de aplicacao nao define o schema.
        VersaoService service = new VersaoService("abc1234", semBuild(),
                flyway(aplicada("18"), aplicada("200"), aplicada("101")));

        assertEquals("200", service.atual().versaoSchema());
    }

    @Test
    void ignoraMigrationComFalhaERepetivel() {
        MigrationInfo falhou = migracao(MigrationVersion.fromVersion("19"), MigrationState.FAILED);
        MigrationInfo repetivel = migracao(null, MigrationState.SUCCESS);
        VersaoService service = new VersaoService("abc1234", semBuild(),
                flyway(aplicada("18"), falhou, repetivel));

        assertEquals("18", service.atual().versaoSchema());
    }

    @Test
    void semMigrationAplicadaOSchemaFicaNulo() {
        assertNull(new VersaoService("abc1234", semBuild(), flyway()).atual().versaoSchema());
    }

    @Test
    void consultaOFlywaySoUmaVezDepoisDeEncontrarOSchema() {
        Flyway flyway = flyway(aplicada("18"));
        VersaoService service = new VersaoService("abc1234", semBuild(), flyway);

        service.atual();
        service.atual();

        verify(flyway, times(1)).info();
    }

    private static MigrationInfo aplicada(String versao) {
        return migracao(MigrationVersion.fromVersion(versao), MigrationState.SUCCESS);
    }

    private static MigrationInfo migracao(MigrationVersion versao, MigrationState estado) {
        MigrationInfo info = mock(MigrationInfo.class);
        when(info.getVersion()).thenReturn(versao);
        when(info.getState()).thenReturn(estado);
        return info;
    }

    private static Flyway flyway(MigrationInfo... aplicadas) {
        MigrationInfoService infos = mock(MigrationInfoService.class);
        when(infos.applied()).thenReturn(aplicadas);
        Flyway flyway = mock(Flyway.class);
        when(flyway.info()).thenReturn(infos);
        return flyway;
    }

    private static ObjectProvider<BuildProperties> build(String instante) {
        Properties propriedades = new Properties();
        propriedades.setProperty("time", instante);
        return provedor(new BuildProperties(propriedades));
    }

    private static ObjectProvider<BuildProperties> semBuild() {
        return provedor(null);
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<BuildProperties> provedor(BuildProperties build) {
        ObjectProvider<BuildProperties> provedor = mock(ObjectProvider.class);
        when(provedor.getIfAvailable()).thenReturn(build);
        return provedor;
    }
}
