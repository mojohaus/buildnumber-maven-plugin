package org.codehaus.mojo.build;

/**
 * The MIT License
 *
 * Copyright (c) 2015 Learning Commons, University of Calgary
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
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.MessageFormat;
import java.time.OffsetDateTime;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Properties;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import org.apache.maven.execution.MavenSession;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.project.MavenProject;
import org.apache.maven.scm.ScmException;
import org.apache.maven.scm.ScmFile;
import org.apache.maven.scm.ScmFileSet;
import org.apache.maven.scm.ScmResult;
import org.apache.maven.scm.command.info.InfoItem;
import org.apache.maven.scm.command.info.InfoScmResult;
import org.apache.maven.scm.command.status.StatusScmResult;
import org.apache.maven.scm.command.update.UpdateScmResult;
import org.apache.maven.scm.command.update.UpdateScmResultWithRevision;
import org.apache.maven.scm.manager.ScmManager;
import org.apache.maven.scm.provider.ScmProvider;
import org.apache.maven.scm.provider.git.gitexe.command.branch.GitBranchCommand;
import org.apache.maven.scm.provider.git.repository.GitScmProviderRepository;
import org.apache.maven.scm.provider.hg.HgScmProvider;
import org.apache.maven.scm.provider.hg.HgUtils;
import org.apache.maven.scm.repository.ScmRepository;

import static java.lang.Boolean.parseBoolean;
import static java.lang.Integer.parseInt;

/**
 * This mojo is designed to give you a build number. So when you might make 100 builds of version 1.0-SNAPSHOT, you can
 * differentiate between them all.
 * <p>
 * The build number is based on the revision number retrieved from SCM. It is known to work with Subversion, GIT, and
 * Mercurial.
 * <p>
 * This mojo can also check to make sure that you have checked everything into SCM, before issuing the build number.
 * That behaviour can be suppressed, and then the latest local build number is used.
 * <p>
 * Build numbers are not automatically reflected in your artifact's filename, but can be added to the metadata. You can
 * access the build number in your pom with ${buildNumber}. You can also access ${timestamp} and the SCM branch of the
 * build (if applicable) in ${scmBranch}
 * <p>
 * Note that there are several <code><strong>doFoo</strong></code> parameters. These parameters (doCheck, doUpdate, etc)
 * are the first thing evaluated. If there is no matching expression, we get the default-value. If there is (ie
 * <code>-Dmaven.buildNumber.doUpdate=false</code>), we get that value. So if the XML contains
 * <code>&lt;doCheck&gt;true&lt;/doCheck&gt;</code>, then normally that's the final value of the param in question. However,
 * this mojo reverses that behaviour, such that the command line parameters get the last say.
 *
 * @author <a href="mailto:woodj@ucalgary.ca">Julian Wood</a>
 */
@Mojo(name = "create", defaultPhase = LifecyclePhase.INITIALIZE, requiresProject = true, threadSafe = true)
public class CreateMojo extends AbstractScmMojo {
    private static final String DEFAULT_BRANCH_NAME = "UNKNOWN_BRANCH";

    /**
     * You can rename the buildNumber property name to another property name if desired.
     *
     * @since 1.0-beta-1
     */
    @Parameter(property = "maven.buildNumber.buildNumberPropertyName", defaultValue = "buildNumber")
    private String buildNumberPropertyName;

    /**
     * You can rename the timestamp property name to another property name if desired.
     *
     * @since 1.0-beta-1
     */
    @Parameter(property = "maven.buildNumber.timestampPropertyName", defaultValue = "timestamp")
    private String timestampPropertyName;

    /**
     * If this is made true, we check for modified files but does not fail the build. If you like to fail the build such
     * cases you have to set the <code>failTheBuild</code> property as well. Settings doCheck to true a property is set
     * to true if there are changes
     *
     * @since 1.0-beta-1
     */
    @Parameter(property = "maven.buildNumber.doCheck", defaultValue = "false")
    private boolean doCheck;

    /**
     * This will fail the build in cases where doCheck is set to true.
     *
     * @since 3.0.0
     */
    @Parameter(property = "maven.buildNumber.failTheBuild", defaultValue = "true")
    private boolean failTheBuild;

    /**
     * In cases where the doCheck shows that there are changes in the current working copy
     * this property will be set with the value <code>tainted</code> otherwise it will be
     * <code>ok</code>.
     */
    @Parameter(property = "maven.buildNumber.buildTaintedPropertyName", defaultValue = "buildIsTainted")
    private String buildTaintedPropertyName;

    /**
     * If this is made true, then the revision will be updated to the latest in the repo, otherwise it will remain what
     * it is locally. Note that this used to be inverted (skipUpdate), but needed to be changed to allow releases to
     * work. This corresponds to 'svn update'.
     *
     * @since 1.0-beta-1
     */
    @Parameter(property = "maven.buildNumber.doUpdate", defaultValue = "false")
    private boolean doUpdate;

    /**
     * Specify a message as specified by java.text.MessageFormat. This triggers "items" configuration to be read
     *
     * @since 1.0-beta-1
     */
    @Parameter(property = "maven.buildNumber.format")
    private String format;

    /**
     * Properties file to be created when "format" is not null and item has "buildNumber". See Usage for details
     *
     * @since 1.0-beta-2
     */
    @Parameter(defaultValue = "${basedir}/buildNumber.properties")
    private File buildNumberPropertiesFileLocation;

    /**
     * Specify the corresponding items for the format message, as specified by java.text.MessageFormat. Special item
     * values are "scmVersion", "scmBranch", "timestamp" and "buildNumber[digits]", where [digits] are optional digits added to the
     * end of the number to select a property.
     *
     * @since 1.0-beta-1
     */
    @Parameter
    private List<?> items;

    /**
     * The locale used for date and time formatting. The locale name should be in the format defined in
     * {@link Locale#toString()}. The default locale is the platform default returned by {@link Locale#getDefault()}.
     *
     * @since 1.0-beta-2
     */
    @Parameter(property = "maven.buildNumber.locale")
    private String locale;

    /**
     * Apply this {@link java.text.SimpleDateFormat} to the timestamp only (as opposed to the <code>format</code> parameter).
     *
     * @since 1.0-beta-2
     */
    @Parameter(property = "maven.buildNumber.timestampFormat")
    private String timestampFormat;

    /**
     * The timezone of the generated timestamp. If blank will default to {@link TimeZone#getDefault()}
     *
     * @since 3.0.0
     */
    @Parameter(property = "maven.buildNumber.timestampTimeZone", defaultValue = "")
    private String timezone;

    /**
     * Selects alternative SCM provider implementations. Each map key denotes the original provider type as given in the
     * SCM URL like "cvs" or "svn", the map value specifies the provider type of the desired implementation to use
     * instead. In other words, this map configures a substitution mapping for SCM providers.
     *
     * @since 1.0-beta-3
     */
    @Parameter
    private Map<String, String> providerImplementations;

    /**
     * If set to true, will get the scm revision once for all modules of a multi-module project instead of fetching once
     * for each module.
     *
     * @since 1.0-beta-3
     */
    @Parameter(property = "maven.buildNumber.getRevisionOnlyOnce", defaultValue = "false")
    private boolean getRevisionOnlyOnce;

    /**
     * You can rename the scmBranch property name to another property name if desired.
     *
     * @since 1.0-beta-4
     */
    @Parameter(property = "maven.buildNumber.scmBranchPropertyName", defaultValue = "scmBranch")
    private String scmBranchPropertyName;

    /**
     * A regular expression for Subversion repositories that do not use the <code>trunk</code>, <code>branches</code>
     * and <code>tags</code> layout. It is searched for in the SCM URL, and if it is found, its first capturing group is
     * the branch name. Otherwise, also when the expression has no group, the branch name is resolved as without this
     * parameter. It applies only where the branch name is taken from the URL: Git and Mercurial report the branch
     * themselves, and the URL is used only if they do not, as with a detached HEAD.
     *
     * @since 3.4.2
     */
    @Parameter(property = "maven.buildNumber.scmBranchNamePattern")
    private String scmBranchNamePattern;

    /**
     * You can rename the revisionTimestamp property name to another property name if desired.
     *
     * @since 3.4.2
     */
    @Parameter(property = "maven.buildNumber.revisionTimestampPropertyName", defaultValue = "revisionTimestamp")
    private String revisionTimestampPropertyName;

    /**
     * Apply this {@link java.time.format.DateTimeFormatter} pattern to the revisionTimestamp. The date is converted to
     * UTC first. If not set, the value is in ISO 8601 format with the offset that the SCM reports, for example
     * <code>2026-07-29T18:40:00-03:00</code>.
     *
     * @since 3.4.2
     */
    @Parameter(property = "maven.buildNumber.revisionTimestampFormat")
    private String revisionTimestampFormat;

    /**
     * If this is made true, the date of the last change is read from the SCM and stored in the property named by
     * <code>revisionTimestampPropertyName</code>. For Git it is the author date of the last commit that is not a merge,
     * for Subversion the last changed date that <code>svn info</code> reports. If the SCM gives no date, as with
     * Mercurial or the svnjava provider, the property is not set and a warning is logged.
     *
     * @since 3.4.2
     */
    @Parameter(property = "maven.buildNumber.getRevisionTimestamp", defaultValue = "false")
    private boolean getRevisionTimestamp;

    // ////////////////////////////////////// internal maven components ///////////////////////////////////

    /**
     * Contains the full list of projects in the reactor.
     *
     * @since 1.0-beta-3
     */
    @Parameter(defaultValue = "${reactorProjects}", readonly = true, required = true)
    private List<MavenProject> reactorProjects;

    @Parameter(defaultValue = "${session}", readonly = true, required = true)
    private MavenSession session;

    // ////////////////////////////////////// internal variables ///////////////////////////////////

    private String revision;

    private boolean useScm;

    private String revisionTimestamp;

    @Override
    public void execute() throws MojoExecutionException, MojoFailureException {
        String buildIsTainted = "ok";

        if (skip) {
            getLog().info("Skipping execution.");
            return;
        }

        if (providerImplementations != null) {
            changeProviderImplementation();
        }
        Date now = Calendar.getInstance().getTime();
        if (format != null) {
            if (items == null) {
                throw new MojoExecutionException(
                        " if you set a format, you must provide at least one item, " + "please check documentation ");
            }
            Object[] itemAry = handleItems(now);

            revision = format(itemAry);
        } else {
            // Check if the plugin has already run.
            revision = project.getProperties().getProperty(this.buildNumberPropertyName);
            if (this.getRevisionOnlyOnce && revision != null) {
                getLog().debug("Revision available from previous execution");
                return;
            }

            if (doCheck) {
                StringBuilder message = new StringBuilder();
                if (doLocalModificationExist(message)) {
                    buildIsTainted = "tainted";
                    if (failTheBuild) {
                        throw new MojoExecutionException(
                                "Cannot create the build number because you have local modifications : \n" + message);
                    }
                }
            } else {
                getLog().debug("Checking for local modifications: skipped.");
            }

            if (session.getSettings().isOffline()) {
                getLog().info("maven is executed in offline mode, Updating project files from SCM: skipped.");
            } else {
                if (doUpdate) {
                    // we update your local repo
                    // even after you commit, your revision stays the same until you update, thus this
                    // action
                    List<ScmFile> changedFiles = update();
                    for (ScmFile file : changedFiles) {
                        getLog().debug("Updated: " + file);
                    }
                    if (changedFiles.isEmpty()) {
                        getLog().debug("No files needed updating.");
                    }
                } else {
                    getLog().debug("Updating project files from SCM: skipped.");
                }
            }
            revision = getRevision();
        }

        if (getRevisionTimestamp) {
            revisionTimestamp = createRevisionTimestamp();
        }

        if (project != null) {
            buildNumberAndTimeStampForReactorProjects(now, buildIsTainted);
        }
    }

    private Object[] handleItems(Date now) throws MojoExecutionException {
        // needs to be an array
        // look for special values
        Object[] itemAry = new Object[items.size()];
        for (int i = 0; i < items.size(); i++) {
            Object item = items.get(i);
            if (item instanceof String) {
                String s = (String) item;
                if ("timestamp".equals(s)) {
                    itemAry[i] = now;
                } else if (s.startsWith("scmVersion")) {
                    useScm = true;
                    itemAry[i] = getRevision();
                } else if (s.startsWith("scmBranch")) {
                    useScm = true;
                    itemAry[i] = getScmBranch();
                } else if (s.startsWith("buildNumber")) {
                    // check for properties file
                    File propertiesFile = this.buildNumberPropertiesFileLocation;

                    createPropertiesFileIfNotExists(propertiesFile);

                    Properties properties = new Properties();
                    String buildNumberString = null;
                    try (FileInputStream inputStream = new FileInputStream(propertiesFile)) {
                        // get the number for the buildNumber specified
                        properties.load(inputStream);
                        buildNumberString = properties.getProperty(s);
                        if (buildNumberString == null) {
                            buildNumberString = "0";
                        }
                        int buildNumber = parseInt(buildNumberString);

                        // store the increment
                        properties.setProperty(s, String.valueOf(++buildNumber));
                        try (FileOutputStream outputStream = new FileOutputStream(propertiesFile)) {
                            properties.store(outputStream, "maven.buildNumber.plugin properties file");
                        }

                        // use in the message (format)
                        itemAry[i] = buildNumber;
                    } catch (NumberFormatException e) {
                        throw new MojoExecutionException(
                                "Couldn't parse buildNumber in properties file to an Integer: " + buildNumberString);
                    } catch (IOException e) {
                        throw new MojoExecutionException("Couldn't load properties file: " + propertiesFile, e);
                    }
                } else {
                    itemAry[i] = item;
                }
            } else {
                itemAry[i] = item;
            }
        }
        return itemAry;
    }

    private void createPropertiesFileIfNotExists(File propertiesFile) throws MojoExecutionException {
        // create if not exists
        if (!propertiesFile.exists()) {
            try {
                if (!propertiesFile.getParentFile().exists()) {
                    propertiesFile.getParentFile().mkdirs();
                }
                propertiesFile.createNewFile();
            } catch (IOException e) {
                throw new MojoExecutionException("Couldn't create properties file: " + propertiesFile, e);
            }
        }
    }

    private void buildNumberAndTimeStampForReactorProjects(Date now, String taintedValue)
            throws MojoExecutionException {
        String timestamp = String.valueOf(now.getTime());
        if (timestampFormat != null) {
            if (timestampFormat.matches("\\{0,date,[^\\}]+\\}")) {
                getLog().warn("The timestampFormat parameter now uses java.text.SimpleDateFormat.");
                getLog().warn("Please update your POM as support for java.text.MessageFormat may be removed.");
                timestamp = Utils.createTimestamp(
                        timestampFormat.replaceFirst("\\{0,date,([^\\}]+)\\}", "$1"), timezone, now);
            } else {
                timestamp = Utils.createTimestamp(timestampFormat, timezone, now);
            }
        }

        getLog().info(MessageFormat.format("Storing buildNumber: {0} at timestamp: {1}", revision, timestamp));
        if (revision != null) {
            project.getProperties().put(buildNumberPropertyName, revision);
        }
        project.getProperties().put(timestampPropertyName, timestamp);

        if (revisionTimestamp != null) {
            getLog().info("Storing revisionTimestamp: " + revisionTimestamp);
            project.getProperties().put(revisionTimestampPropertyName, revisionTimestamp);
        }

        String scmBranch = getScmBranch();
        getLog().info("Storing scmBranch: " + scmBranch);
        project.getProperties().put(scmBranchPropertyName, scmBranch);

        // Add the revision and timestamp properties to each project in the reactor
        if (getRevisionOnlyOnce && reactorProjects != null) {
            Iterator<MavenProject> projIter = reactorProjects.iterator();
            while (projIter.hasNext()) {
                MavenProject nextProj = projIter.next();
                if (revision != null) {
                    nextProj.getProperties().put(this.buildNumberPropertyName, revision);
                }
                nextProj.getProperties().put(this.timestampPropertyName, timestamp);
                nextProj.getProperties().put(this.scmBranchPropertyName, scmBranch);
                nextProj.getProperties().put(this.buildTaintedPropertyName, taintedValue);
                if (revisionTimestamp != null) {
                    nextProj.getProperties().put(this.revisionTimestampPropertyName, revisionTimestamp);
                }
            }
        }
    }

    /**
     * Returns {@code null}, after a warning, if the SCM gives no date for the last change.
     */
    private String createRevisionTimestamp() {
        String reason = "the SCM provider reports no date";
        try {
            OffsetDateTime dateTime = getScmLastChangedDateTime();
            if (dateTime != null) {
                return Utils.createTimestamp(revisionTimestampFormat, dateTime);
            }
        } catch (ScmException e) {
            reason = e.getCause() == null
                    ? e.getMessage()
                    : e.getMessage() + " " + e.getCause().getMessage();
        }
        getLog().warn("Cannot get the date of the last change, not setting the " + revisionTimestampPropertyName
                + " property: " + reason);
        return null;
    }

    private void changeProviderImplementation() {
        for (Entry<String, String> entry : providerImplementations.entrySet()) {
            String providerType = entry.getKey();
            String providerImplementation = entry.getValue();
            getLog().info("Change the default '" + providerType + "' provider implementation to '"
                    + providerImplementation + "'.");
            scmManager.setScmProviderImplementation(providerType, providerImplementation);
        }
    }

    /**
     * Formats the given argument using the configured format template and locale.
     *
     * @param arguments arguments to be formatted @ @return formatted result
     */
    private String format(Object[] arguments) {
        Locale l = Locale.getDefault();
        if (locale != null) {
            String[] parts = locale.split("_", 3);
            if (parts.length <= 1) {
                l = new Locale(locale);
            } else if (parts.length == 2) {
                l = new Locale(parts[0], parts[1]);
            } else {
                l = new Locale(parts[0], parts[1], parts[2]);
            }
        }

        return new MessageFormat(format, l).format(arguments);
    }

    private boolean doLocalModificationExist(StringBuilder message) throws MojoExecutionException {
        boolean result = false;

        getLog().debug("Verifying there are no local modifications ...");

        List<ScmFile> changedFiles;

        try {
            changedFiles = getStatus();
        } catch (ScmException e) {
            throw new MojoExecutionException("An error has occurred while checking scm status.", e);
        }

        if (!changedFiles.isEmpty()) {
            for (ScmFile file : changedFiles) {
                message.append(file.toString());

                message.append(System.lineSeparator());
            }

            result = true;
        }

        return result;
    }

    public List<ScmFile> update() throws MojoExecutionException {
        try {
            ScmRepository repository = getScmRepository();

            ScmProvider scmProvider = scmManager.getProviderByRepository(repository);

            UpdateScmResult result = scmProvider.update(repository, new ScmFileSet(scmDirectory));

            if (result == null) {
                return Collections.emptyList();
            }

            checkResult(result);

            if (result instanceof UpdateScmResultWithRevision) {
                String revision = ((UpdateScmResultWithRevision) result).getRevision();
                getLog().info("Got a revision during update: " + revision);
                this.revision = revision;
            }

            return result.getUpdatedFiles();
        } catch (ScmException e) {
            throw new MojoExecutionException("Couldn't update project. " + e.getMessage(), e);
        }
    }

    public List<ScmFile> getStatus() throws ScmException {

        ScmRepository repository = getScmRepository();

        ScmProvider scmProvider = scmManager.getProviderByRepository(repository);

        StatusScmResult result = scmProvider.status(repository, new ScmFileSet(scmDirectory));

        if (result == null) {
            return Collections.emptyList();
        }

        checkResult(result);

        return result.getChangedFiles();
    }

    /**
     * Get the branch info for this revision from the repository. For svn, it is in svn info.
     *
     * @return
     * @throws MojoExecutionException
     * @throws MojoExecutionException
     */
    public String getScmBranch() throws MojoExecutionException {
        try {
            ScmRepository repository = getScmRepository();
            ScmProvider provider = scmManager.getProviderByRepository(repository);
            /* git branch can be obtained directly by a command */
            if (GitScmProviderRepository.PROTOCOL_GIT.equals(provider.getScmType())) {
                ScmFileSet fileSet = new ScmFileSet(scmDirectory);
                return GitBranchCommand.getCurrentBranch(
                        (GitScmProviderRepository) repository.getProviderRepository(), fileSet);
            } else if (provider instanceof HgScmProvider) {
                /* hg branch can be obtained directly by a command */
                HgOutputConsumer consumer = new HgOutputConsumer();
                ScmResult result = HgUtils.execute(consumer, scmDirectory, new String[] {"id", "-b"});
                checkResult(result);
                if (consumer.getOutput() != null && !consumer.getOutput().isEmpty()) {
                    return consumer.getOutput();
                }
            }
        } catch (ScmException e) {
            getLog().warn("Cannot get the branch information from the git repository: \n" + e.getLocalizedMessage());
        }

        return getScmBranchFromUrl();
    }

    private String getScmBranchFromUrl() throws MojoExecutionException {
        String scmUrl = null;
        try {
            ScmRepository repository = getScmRepository();
            InfoScmResult scmResult = info(repository, new ScmFileSet(scmDirectory));
            if (scmResult == null || !scmResult.isSuccess()) {
                getLog().debug("Cannot get the branch information from the scm repository : "
                        + (scmResult == null ? "" : scmResult.getCommandOutput()));
                return DEFAULT_BRANCH_NAME;
            }
            if (scmResult.getInfoItems().isEmpty()) {
                if (!(revisionOnScmFailure == null || revisionOnScmFailure.isEmpty())) {
                    setDoCheck(false);
                    setDoUpdate(false);

                    return DEFAULT_BRANCH_NAME;
                }
            }
            if (!scmResult.getInfoItems().isEmpty()) {
                InfoItem info = scmResult.getInfoItems().get(0);
                scmUrl = info.getURL();
            }
        } catch (ScmException e) {
            if (!(revisionOnScmFailure == null || revisionOnScmFailure.isEmpty())) {
                getLog().warn("Cannot get the branch information from the scm repository, proceeding with "
                        + DEFAULT_BRANCH_NAME + " : \n" + e.getLocalizedMessage());

                setDoCheck(false);
                setDoUpdate(false);

                return DEFAULT_BRANCH_NAME;
            }
            throw new MojoExecutionException(
                    "Cannot get the branch information from the scm repository : \n" + e.getLocalizedMessage(), e);
        }

        try {
            return filterBranchFromScmUrl(scmUrl);
        } catch (PatternSyntaxException e) {
            throw new MojoExecutionException("Invalid scmBranchNamePattern: " + e.getMessage(), e);
        }
    }

    protected String filterBranchFromScmUrl(String scmUrl) {
        if (scmUrl != null && !Utils.isBlank(scmBranchNamePattern)) {
            Matcher matcher = Pattern.compile(scmBranchNamePattern).matcher(scmUrl);
            if (matcher.find() && matcher.groupCount() > 0 && matcher.group(1) != null) {
                return matcher.group(1);
            }
        }

        String scmBranch = "UNKNOWN";

        if (scmUrl != null && scmUrl.contains("/trunk")) {
            scmBranch = "trunk";
        } else if (scmUrl != null && (scmUrl.contains("/branches") || scmUrl.contains("/tags"))) {
            scmBranch = scmUrl.replaceFirst(".*((branches|tags)/[^/]*).*", "$1");
        }
        return scmBranch;
    }

    /**
     * Get the revision info from the repository. For svn, it is svn info
     *
     * @return
     * @throws MojoExecutionException
     */
    public String getRevision() throws MojoExecutionException {

        if (format != null && !useScm) {
            return revision;
        }
        useScm = false;

        try {
            return this.getScmRevision();
        } catch (ScmException e) {
            String warnMessage = "Cannot get the revision information from the scm repository";
            if (!(revisionOnScmFailure == null || revisionOnScmFailure.isEmpty())) {
                getLog().warn(warnMessage + ", proceeding with " + "revision of " + revisionOnScmFailure + " : \n"
                        + e.getLocalizedMessage());

                setDoCheck(false);
                setDoUpdate(false);

                return revisionOnScmFailure;
            }
            if (!failTheBuild) {
                getLog().warn(warnMessage, e);
                return "";
            }

            throw new MojoExecutionException(warnMessage + " : \n" + e.getLocalizedMessage(), e);
        }
    }

    // ////////////////////////////////////////////////////////////////////////////////////////////
    // setters to help with test
    public void setScmManager(ScmManager scmManager) {
        this.scmManager = scmManager;
    }

    public void setUrlScm(String urlScm) {
        this.scmConnectionUrl = urlScm;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public void setDoCheck(boolean doCheck) {
        this.doCheck = getBooleanProperty("maven.buildNumber.doCheck", doCheck);
    }

    public void setDoUpdate(boolean doUpdate) {
        this.doUpdate = getBooleanProperty("maven.buildNumber.doUpdate", doUpdate);
    }

    private boolean getBooleanProperty(String key, boolean defaultValue) {
        String systemProperty = System.getProperty(key);
        if (systemProperty == null) {
            return defaultValue;
        } else {
            return parseBoolean(systemProperty);
        }
    }

    void setFormat(String format) {
        this.format = format;
    }

    void setLocale(String locale) {
        this.locale = locale;
    }

    void setItems(List<?> items) {
        this.items = items;
    }

    public void setBuildNumberPropertiesFileLocation(File buildNumberPropertiesFileLocation) {
        this.buildNumberPropertiesFileLocation = buildNumberPropertiesFileLocation;
    }

    public void setScmDirectory(File scmDirectory) {
        this.scmDirectory = scmDirectory;
    }

    public void setRevisionOnScmFailure(String revisionOnScmFailure) {
        this.revisionOnScmFailure = revisionOnScmFailure;
    }

    public void setShortRevisionLength(int shortRevision) {
        this.shortRevisionLength = shortRevision;
    }

    public void setFailTheBuild(boolean failTheBuild) {
        this.failTheBuild = failTheBuild;
    }

    public void setScmBranchNamePattern(String scmBranchNamePattern) {
        this.scmBranchNamePattern = scmBranchNamePattern;
    }
}
