package org.codehaus.mojo.build;

/**
 * The MIT License
 *
 * Copyright (c) 2015 Codehaus
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy of this software and
 * associated documentation files (the "Software"), to deal in the Software without restriction,
 * including without limitation the rights to use, copy, modify, merge, publish, distribute,
 * sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all copies or
 * substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT
 * NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
 * NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM,
 * DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
 */
import javax.inject.Inject;

import java.io.File;
import java.time.OffsetDateTime;

import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.project.MavenProject;
import org.apache.maven.scm.CommandParameter;
import org.apache.maven.scm.CommandParameters;
import org.apache.maven.scm.ScmException;
import org.apache.maven.scm.ScmFileSet;
import org.apache.maven.scm.ScmResult;
import org.apache.maven.scm.ScmTag;
import org.apache.maven.scm.command.info.InfoItem;
import org.apache.maven.scm.command.info.InfoScmResult;
import org.apache.maven.scm.manager.ScmManager;
import org.apache.maven.scm.provider.ScmProviderRepository;
import org.apache.maven.scm.provider.ScmProviderRepositoryWithHost;
import org.apache.maven.scm.provider.git.repository.GitScmProviderRepository;
import org.apache.maven.scm.repository.ScmRepository;
import org.apache.maven.settings.Server;
import org.apache.maven.settings.Settings;
import org.apache.maven.settings.building.SettingsProblem;
import org.apache.maven.settings.crypto.DefaultSettingsDecryptionRequest;
import org.apache.maven.settings.crypto.SettingsDecrypter;
import org.apache.maven.settings.crypto.SettingsDecryptionResult;

public abstract class AbstractScmMojo extends AbstractMojo {
    /**
     * The SCM connection URL of the project, from <code>scm/connection</code> in the POM.
     *
     * @since 1.0-beta-5
     */
    @Parameter(defaultValue = "${project.scm.connection}", alias = "readUrlScm", readonly = true)
    protected String scmConnectionUrl;

    /**
     * The SCM developer connection URL of the project, from <code>scm/developerConnection</code> in the POM. It is
     * used when the connection URL is blank.
     *
     * @since 1.0-beta-5
     */
    @Parameter(defaultValue = "${project.scm.developerConnection}", alias = "urlScm", readonly = true)
    protected String scmDeveloperConnectionUrl;

    /**
     * The SCM tag of the project, from <code>scm/tag</code> in the POM.
     *
     * @since 1.4
     */
    @Parameter(defaultValue = "${project.scm.tag}", readonly = true)
    protected String scmTag;

    /**
     * The username that is used when connecting to the SCM system.
     *
     * @since 1.0-beta-1
     */
    @Parameter(property = "username")
    protected String username;

    /**
     * The password that is used when connecting to the SCM system.
     *
     * @since 1.0-beta-1
     */
    @Parameter(property = "password")
    protected String password;

    /**
     * Issue SCM actions at this local directory
     *
     * @since 1.0-beta-1
     */
    @Parameter(property = "maven.buildNumber.scmDirectory", defaultValue = "${basedir}")
    protected File scmDirectory;

    /**
     * Max length of a revision id (GIT only)
     *
     * @since 1.1
     */
    @Parameter(property = "maven.buildNumber.shortRevisionLength", defaultValue = "0")
    protected int shortRevisionLength;

    /**
     * Setting this value allows the build to continue even in the event of an SCM failure. The value set will be used
     * as the revision string in the event of a failure to retrieve the revision it from the SCM.
     *
     * @since 1.0-beta-2
     */
    @Parameter(property = "maven.buildNumber.revisionOnScmFailure")
    protected String revisionOnScmFailure;

    /**
     * whether to retrieve the revision for the last commit, or the last revision of the repository.
     *
     * @since 1.0-beta-2
     */
    @Parameter(property = "maven.buildNumber.useLastCommittedRevision", defaultValue = "false")
    private boolean useLastCommittedRevision;

    /**
     * Whether to skip this execution.
     *
     * @since 1.3
     */
    @Parameter(property = "maven.buildNumber.skip", defaultValue = "false")
    protected boolean skip;

    /**
     * The Maven settings, used to look up the credentials of the SCM server.
     *
     * @since 1.4
     */
    @Parameter(defaultValue = "${settings}", readonly = true)
    protected Settings settings;

    @Parameter(defaultValue = "${project}", required = true, readonly = true)
    protected MavenProject project;

    @Inject
    protected ScmManager scmManager;

    /**
     * Ignore error when scm url from pom is empty and replace by scm:scmProvider {@link #scmProvider}
     * @since 3.2.1
     */
    @Parameter(property = "maven.buildNumber.ignoreEmptyScmUrl", defaultValue = "false")
    private boolean ignoreEmptyScmUrl;

    /**
     * When scm url is empty, scm provider is needed {@link #ignoreEmptyScmUrl}
     * @since 3.2.1
     */
    @Parameter(property = "maven.buildNumber.scmProvider", defaultValue = "git")
    private String scmProvider;

    @Inject
    private SettingsDecrypter settingsDecrypter;

    /**
     * Load username password from settings.
     */
    private void loadInfosFromSettings(ScmProviderRepositoryWithHost repo) {
        if (username == null || password == null) {
            String host = repo.getHost();

            int port = repo.getPort();

            if (port > 0) {
                host += ":" + port;
            }

            Server server = this.settings.getServer(host);

            if (server != null) {
                setPasswordIfNotEmpty(repo, decrypt(server).getPassword());

                setUserIfNotEmpty(repo, server.getUsername());
            }
        }
    }

    private Server decrypt(Server server) {
        SettingsDecryptionResult result = settingsDecrypter.decrypt(new DefaultSettingsDecryptionRequest(server));
        for (SettingsProblem problem : result.getProblems()) {
            getLog().warn("Failed to decrypt password/passphrase for server " + server.getId()
                    + ", using auth token as is: " + problem.getMessage());
        }
        return result.getServer();
    }

    protected ScmRepository getScmRepository() throws ScmException {
        String repoUrl = Utils.isBlank(this.scmConnectionUrl) ? scmDeveloperConnectionUrl : scmConnectionUrl;
        ScmRepository repository = scmManager.makeScmRepository(
                Utils.isBlank(repoUrl) ? (ignoreEmptyScmUrl ? "scm:" + scmProvider + ":" : "") : repoUrl);

        ScmProviderRepository scmRepo = repository.getProviderRepository();

        if (scmRepo instanceof ScmProviderRepositoryWithHost) {
            loadInfosFromSettings((ScmProviderRepositoryWithHost) scmRepo);
        }

        setPasswordIfNotEmpty(scmRepo, password);

        setUserIfNotEmpty(scmRepo, username);

        return repository;
    }

    private void setPasswordIfNotEmpty(ScmProviderRepository repository, String password) {
        if (!(password == null || password.isEmpty())) {
            repository.setPassword(password);
        }
    }

    private void setUserIfNotEmpty(ScmProviderRepository repository, String user) {
        if (!(user == null || user.isEmpty())) {
            repository.setUser(user);
        }
    }

    protected void checkResult(ScmResult result) throws ScmException {
        if (!result.isSuccess()) {
            // TODO: improve error handling
            getLog().error("Provider message:");

            getLog().error(result.getProviderMessage());

            getLog().error("Command output:");

            getLog().error(result.getCommandOutput());

            throw new ScmException("Error!");
        }
    }

    // TODO this should be rolled into org.apache.maven.scm.provider.ScmProvider and
    //       org.apache.maven.scm.provider.svn.SvnScmProvider

    /**
     * Get info from scm.
     *
     * @param repository
     * @param fileSet
     * @return
     * @throws ScmException
     */
    protected InfoScmResult info(ScmRepository repository, ScmFileSet fileSet) throws ScmException {
        CommandParameters commandParameters = new CommandParameters();

        // only for Git, we will make a test for shortRevisionLength parameter
        if (GitScmProviderRepository.PROTOCOL_GIT.equals(
                        scmManager.getProviderByRepository(repository).getScmType())
                && this.shortRevisionLength > 0) {
            getLog().info("ShortRevision tag detected. The value is '" + this.shortRevisionLength + "'.");
            if (shortRevisionLength >= 0 && shortRevisionLength < 4) {
                getLog().warn(
                                "shortRevision parameter less then 4. ShortRevisionLength is relaying on 'git rev-parese --short=LENGTH' command, accordingly to Git rev-parse specification the LENGTH value is miminum 4. ");
            }
            commandParameters.setInt(CommandParameter.SCM_SHORT_REVISION_LENGTH, this.shortRevisionLength);
        }

        if (!Utils.isBlank(scmTag) && !"HEAD".equals(scmTag)) {
            commandParameters.setScmVersion(CommandParameter.SCM_VERSION, new ScmTag(scmTag));
        }

        return scmManager
                .getProviderByRepository(repository)
                .info(repository.getProviderRepository(), fileSet, commandParameters);
    }

    protected String getScmRevision() throws ScmException {
        ScmRepository repository = getScmRepository();

        InfoScmResult scmResult = info(repository, new ScmFileSet(scmDirectory));

        if (scmResult == null || scmResult.getInfoItems().isEmpty()) {
            return revisionOnScmFailure == null || revisionOnScmFailure.isEmpty() ? null : revisionOnScmFailure;
        }

        checkResult(scmResult);

        InfoItem info = scmResult.getInfoItems().get(0);

        if (useLastCommittedRevision) {
            // It seemed the case that for git getLastChangedRevision()
            // returns null instead of the last revision in contradiction
            // to the above code: scmResult.getInfoItems().get(0);
            String lastChangedRevision = info.getLastChangedRevision();
            if (lastChangedRevision != null) {
                return lastChangedRevision;
            }
        }

        return info.getRevision();
    }

    protected OffsetDateTime getScmLastChangedDateTime() throws ScmException {
        ScmRepository repository = getScmRepository();

        InfoScmResult scmResult = info(repository, new ScmFileSet(scmDirectory));

        if (scmResult != null && !scmResult.isSuccess()) {
            throw new ScmException(scmResult.getProviderMessage() + " " + scmResult.getCommandOutput());
        }

        if (scmResult == null || scmResult.getInfoItems().isEmpty()) {
            return null;
        }

        return scmResult.getInfoItems().get(0).getLastChangedDateTime();
    }
}
