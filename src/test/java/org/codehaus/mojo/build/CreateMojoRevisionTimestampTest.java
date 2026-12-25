package org.codehaus.mojo.build;

import java.io.File;
import java.lang.reflect.Field;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Collections;

import org.apache.maven.plugin.logging.SystemStreamLog;
import org.apache.maven.project.MavenProject;
import org.apache.maven.scm.ScmException;
import org.apache.maven.scm.ScmFileSet;
import org.apache.maven.scm.command.info.InfoItem;
import org.apache.maven.scm.command.info.InfoScmResult;
import org.apache.maven.scm.repository.ScmRepository;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CreateMojoRevisionTimestampTest {
    private static final OffsetDateTime LAST_CHANGE =
            OffsetDateTime.of(2026, 7, 29, 23, 40, 0, 0, ZoneOffset.ofHours(-3));

    private InfoScmResult result = resultOf(LAST_CHANGE);

    private ScmException failure;

    private String warning;

    private final CreateMojo mojo = new CreateMojo() {
        @Override
        protected ScmRepository getScmRepository() {
            return null;
        }

        @Override
        protected InfoScmResult info(ScmRepository repository, ScmFileSet fileSet) throws ScmException {
            if (failure != null) {
                throw failure;
            }
            return result;
        }

        @Override
        public String getScmBranch() {
            return "main";
        }
    };

    private final MavenProject project = new MavenProject();

    @Test
    void defaultFormatIsIso8601WithSeconds() throws Exception {
        execute();

        assertEquals("2026-07-29T23:40:00-03:00", property(project));
    }

    @Test
    void customFormatIsAppliedInUtc() throws Exception {
        set("revisionTimestampFormat", "yyyy-MM-dd HH:mm z");

        execute();

        assertEquals("2026-07-30 02:40 Z", property(project));
    }

    @Test
    void missingDateDoesNotSetProperty() throws Exception {
        result = resultOf(null);
        set("revisionTimestampFormat", "yyyy");

        execute();

        assertFalse(project.getProperties().containsKey("revisionTimestamp"));
    }

    @Test
    void scmFailureDoesNotSetProperty() throws Exception {
        failure = new ScmException("no SCM", new IllegalStateException("no commits yet"));

        execute();

        assertFalse(project.getProperties().containsKey("revisionTimestamp"));
        assertTrue(warning.endsWith("no SCM no commits yet"), warning);
    }

    @Test
    void failedScmCommandIsReported() throws Exception {
        result = new InfoScmResult("svn info", "The svn command failed.", "not a working copy", false);

        execute();

        assertFalse(project.getProperties().containsKey("revisionTimestamp"));
        assertTrue(warning.endsWith("The svn command failed. not a working copy"), warning);
    }

    @Test
    void getRevisionOnlyOnceSetsPropertyInAllReactorProjects() throws Exception {
        MavenProject module = new MavenProject();
        set("getRevisionOnlyOnce", true);
        set("reactorProjects", Arrays.asList(project, module));

        execute();

        assertEquals("2026-07-29T23:40:00-03:00", property(module));
    }

    /**
     * Uses the "format" mode, which needs neither a session nor an SCM to create the build number.
     */
    private void execute() throws Exception {
        mojo.setLog(new SystemStreamLog() {
            @Override
            public void warn(CharSequence content) {
                warning = content.toString();
            }
        });
        mojo.project = project;
        mojo.scmDirectory = new File(".");
        mojo.setFormat("{0}");
        mojo.setItems(Collections.singletonList("1"));
        set("getRevisionTimestamp", true);
        set("buildNumberPropertyName", "buildNumber");
        set("timestampPropertyName", "timestamp");
        set("scmBranchPropertyName", "scmBranch");
        set("buildTaintedPropertyName", "buildIsTainted");
        set("revisionTimestampPropertyName", "revisionTimestamp");

        mojo.execute();
    }

    private static InfoScmResult resultOf(OffsetDateTime lastChange) {
        InfoItem item = new InfoItem();
        if (lastChange != null) {
            item.setLastChangedDateTime(lastChange);
        }
        return new InfoScmResult("info", Collections.singletonList(item));
    }

    private static String property(MavenProject mavenProject) {
        return mavenProject.getProperties().getProperty("revisionTimestamp");
    }

    private void set(String name, Object value) throws ReflectiveOperationException {
        Field field = CreateMojo.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(mojo, value);
    }
}
