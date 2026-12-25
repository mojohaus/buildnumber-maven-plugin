package org.codehaus.mojo.build;

import java.lang.reflect.Field;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Collections;

import org.apache.maven.project.MavenProject;
import org.apache.maven.scm.ScmException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class CreateMojoRevisionTimestampTest {
    private static final OffsetDateTime LAST_CHANGE =
            OffsetDateTime.of(2026, 7, 29, 23, 40, 0, 0, ZoneOffset.ofHours(-3));

    private OffsetDateTime lastChange = LAST_CHANGE;

    private ScmException failure;

    private final CreateMojo mojo = new CreateMojo() {
        @Override
        protected OffsetDateTime getScmLastChangedDateTime() throws ScmException {
            if (failure != null) {
                throw failure;
            }
            return lastChange;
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
        lastChange = null;
        set("revisionTimestampFormat", "yyyy");

        execute();

        assertFalse(project.getProperties().containsKey("revisionTimestamp"));
    }

    @Test
    void scmFailureDoesNotSetProperty() throws Exception {
        failure = new ScmException("no SCM");

        execute();

        assertFalse(project.getProperties().containsKey("revisionTimestamp"));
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
        mojo.project = project;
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

    private static String property(MavenProject mavenProject) {
        return mavenProject.getProperties().getProperty("revisionTimestamp");
    }

    private void set(String name, Object value) throws ReflectiveOperationException {
        Field field = CreateMojo.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(mojo, value);
    }
}
