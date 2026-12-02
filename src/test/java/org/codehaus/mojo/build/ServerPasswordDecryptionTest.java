package org.codehaus.mojo.build;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;

import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.scm.repository.ScmRepository;
import org.apache.maven.settings.Server;
import org.apache.maven.settings.Settings;
import org.codehaus.plexus.ContainerConfiguration;
import org.codehaus.plexus.DefaultContainerConfiguration;
import org.codehaus.plexus.DefaultPlexusContainer;
import org.codehaus.plexus.PlexusConstants;
import org.codehaus.plexus.PlexusContainer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sonatype.plexus.components.cipher.DefaultPlexusCipher;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The password of a server in the settings is decrypted with the {@code settings-security.xml} master password,
 * through the components Maven provides, in a real Plexus container.
 */
class ServerPasswordDecryptionTest {

    private static final String MASTER_PASSWORD = "master-secret";

    private static final String SERVER_PASSWORD = "server-secret";

    @TempDir
    Path tempDir;

    private String previousSecurityLocation;

    private PlexusContainer container;

    @BeforeEach
    void setUp() throws Exception {
        DefaultPlexusCipher cipher = new DefaultPlexusCipher();
        String encryptedMaster = cipher.encryptAndDecorate(MASTER_PASSWORD, "settings.security");
        Path securityFile = tempDir.resolve("settings-security.xml");
        Files.write(
                securityFile,
                ("<settingsSecurity><master>" + encryptedMaster + "</master></settingsSecurity>")
                        .getBytes(StandardCharsets.UTF_8));
        previousSecurityLocation = System.setProperty("settings.security", securityFile.toString());

        ContainerConfiguration configuration = new DefaultContainerConfiguration()
                .setClassPathScanning(PlexusConstants.SCANNING_INDEX)
                .setAutoWiring(true);
        DefaultPlexusContainer plexus = new DefaultPlexusContainer(configuration);
        plexus.addPlexusInjector(Collections.emptyList(), binder -> binder.bind(ScmMojo.class));
        container = plexus;
    }

    @AfterEach
    void tearDown() {
        if (container != null) {
            container.dispose();
        }
        if (previousSecurityLocation == null) {
            System.clearProperty("settings.security");
        } else {
            System.setProperty("settings.security", previousSecurityLocation);
        }
    }

    @Test
    void shouldDecryptTheServerPassword() throws Exception {
        String encrypted = new DefaultPlexusCipher().encryptAndDecorate(SERVER_PASSWORD, MASTER_PASSWORD);

        assertEquals(SERVER_PASSWORD, passwordOf(encrypted));
    }

    @Test
    void shouldKeepAPlainPassword() throws Exception {
        assertEquals("plain", passwordOf("plain"));
    }

    @Test
    void shouldKeepAnUndecryptablePassword() throws Exception {
        String encryptedWithAnotherMaster = new DefaultPlexusCipher().encryptAndDecorate(SERVER_PASSWORD, "other");

        assertEquals(encryptedWithAnotherMaster, passwordOf(encryptedWithAnotherMaster));
    }

    private String passwordOf(String serverPassword) throws Exception {
        Server server = new Server();
        server.setId("scm.example.com");
        server.setUsername("user");
        server.setPassword(serverPassword);
        Settings settings = new Settings();
        settings.addServer(server);

        ScmMojo mojo = container.lookup(ScmMojo.class);
        mojo.settings = settings;
        mojo.scmConnectionUrl = "scm:git:https://scm.example.com/repo.git";

        ScmRepository repository = mojo.getScmRepository();
        return repository.getProviderRepository().getPassword();
    }

    /** Exposes the credential lookup of {@link AbstractScmMojo}. */
    public static class ScmMojo extends AbstractScmMojo {
        @Override
        public void execute() throws MojoExecutionException {
            // not needed
        }
    }
}
