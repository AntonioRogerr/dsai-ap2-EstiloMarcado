package br.ufpa.dsai.estilomarcado.versao;

import java.time.Instant;
import java.util.Arrays;
import java.util.Comparator;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationVersion;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.info.BuildProperties;
import org.springframework.stereotype.Service;

/**
 * Identifica a versao publicada: commit da imagem, data do build e schema do banco.
 */
@Service
public class VersaoService {
    static final String DESCONHECIDO = "desconhecido";

    public record Versao(String commit, String dataBuild, String versaoSchema) {}

    private final String commit;
    private final BuildProperties build;
    private final Flyway flyway;
    // As migrations so rodam na subida; depois de lida, a versao nao muda.
    private volatile String versaoSchema;

    public VersaoService(@Value("${GIT_SHA:" + DESCONHECIDO + "}") String commit,
            ObjectProvider<BuildProperties> build, Flyway flyway) {
        this.commit = commit == null || commit.isBlank() ? DESCONHECIDO : commit.strip();
        this.build = build.getIfAvailable();
        this.flyway = flyway;
    }

    public Versao atual() {
        Instant dataBuild = build == null ? null : build.getTime();
        return new Versao(commit, dataBuild == null ? null : dataBuild.toString(), versaoSchema());
    }

    private String versaoSchema() {
        if (versaoSchema == null) {
            // Com out-of-order, a ultima migration aplicada pode ter numero menor;
            // o schema corresponde a maior versao aplicada com sucesso.
            versaoSchema = Arrays.stream(flyway.info().applied())
                    .filter(migracao -> migracao.getVersion() != null && !migracao.getState().isFailed())
                    .map(MigrationInfo::getVersion)
                    .max(Comparator.naturalOrder())
                    .map(MigrationVersion::getVersion)
                    .orElse(null);
        }
        return versaoSchema;
    }
}
