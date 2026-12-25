package org.codehaus.mojo.build;

/**
 * The MIT License
 *
 * Copyright (c) 2005 Learning Commons, University of Calgary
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
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.apache.maven.scm.CommandParameters;
import org.apache.maven.scm.ScmBranch;
import org.apache.maven.scm.ScmException;
import org.apache.maven.scm.ScmFileSet;
import org.apache.maven.scm.ScmVersion;
import org.apache.maven.scm.command.add.AddScmResult;
import org.apache.maven.scm.command.blame.BlameScmRequest;
import org.apache.maven.scm.command.blame.BlameScmResult;
import org.apache.maven.scm.command.branch.BranchScmResult;
import org.apache.maven.scm.command.changelog.ChangeLogScmRequest;
import org.apache.maven.scm.command.changelog.ChangeLogScmResult;
import org.apache.maven.scm.command.checkin.CheckInScmResult;
import org.apache.maven.scm.command.checkout.CheckOutScmResult;
import org.apache.maven.scm.command.diff.DiffScmResult;
import org.apache.maven.scm.command.edit.EditScmResult;
import org.apache.maven.scm.command.export.ExportScmResult;
import org.apache.maven.scm.command.list.ListScmResult;
import org.apache.maven.scm.command.mkdir.MkdirScmResult;
import org.apache.maven.scm.command.remove.RemoveScmResult;
import org.apache.maven.scm.command.status.StatusScmResult;
import org.apache.maven.scm.command.tag.TagScmResult;
import org.apache.maven.scm.command.unedit.UnEditScmResult;
import org.apache.maven.scm.command.update.UpdateScmResult;
import org.apache.maven.scm.manager.NoSuchScmProviderException;
import org.apache.maven.scm.manager.ScmManager;
import org.apache.maven.scm.provider.ScmProvider;
import org.apache.maven.scm.repository.ScmRepository;
import org.apache.maven.scm.repository.ScmRepositoryException;
import org.apache.maven.scm.repository.UnknownRepositoryStructure;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static java.util.Arrays.asList;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TestCreateMojo {
    @TempDir
    File folder;

    @Test
    void messageFormat() throws Exception {
        CreateMojo mojo = new CreateMojo();
        mojo.setFormat("At {1,time} on {1,date}, there was {2} on planet {0,number,integer}.");
        mojo.setItems(asList(7, "timestamp", "a disturbance in the Force"));

        Locale currentLocale = Locale.getDefault();
        try {
            Locale.setDefault(Locale.US);

            mojo.execute();

            String rev = mojo.getRevision();
            // https://bugs.openjdk.org/browse/JDK-8284840 from Java 20 date format changed
            assertTrue(
                    rev.matches(
                            "^At (\\d{1,2}:?){3}([  \\u202F])(AM|PM) on \\w{3} \\d{1,2}, \\d{4}, there was a disturbance in the Force on planet 7."),
                    "Revision '" + rev + "' has wrong format.");

        } finally {
            Locale.setDefault(currentLocale);
        }
    }

    /**
     * Test that dates are correctly formatted for different locales.
     */
    @Test
    void locale() throws Exception {
        Date date = new Date(0); // the epoch
        CreateMojo mojo = new CreateMojo();

        mojo.setFormat("{0,date}");
        mojo.setItems(asList(date));

        mojo.execute();
        assertEquals(DateFormat.getDateInstance(DateFormat.DEFAULT).format(date), mojo.getRevision());

        mojo.setLocale("en");
        mojo.execute();
        SimpleDateFormat dateFormat = new SimpleDateFormat("MMM dd, yyyy", new Locale("en "));
        dateFormat.parse(mojo.getRevision());
        // assertEquals( "Jan 1, 1970", mojo.getRevision() );

        mojo.setLocale("fi");
        mojo.execute();
        dateFormat = new SimpleDateFormat("dd.mm.yyyy");
        dateFormat.parse(mojo.getRevision());
        // assertEquals( "1.1.1970", mojo.getRevision() );

        mojo.setLocale("de");
        mojo.execute();
        dateFormat = new SimpleDateFormat("dd.mm.yyyy");
        dateFormat.parse(mojo.getRevision());
        // assertEquals( "01.01.1970", mojo.getRevision() );
    }

    @Test
    void sequenceFormat() throws Exception {
        CreateMojo mojo = new CreateMojo();
        mojo.setBuildNumberPropertiesFileLocation(new File(folder, "target/buildNumber.properties"));
        mojo.setFormat("{0,number}.{1,number}.{2,number}");
        mojo.setItems(asList("buildNumber0", "buildNumber1", "buildNumber2"));

        File file = new File(folder, "target/buildNumber.properties");
        file.delete();

        mojo.execute();

        String rev = mojo.getRevision();

        assertTrue(rev.matches("(\\d+\\.?){3}"), "Revision '" + rev + "' has wrong format.");

        assertTrue(file.exists());
    }

    @Test
    void filterBranchFromScmUrl() {
        CreateMojo mojo = new CreateMojo();
        String scmUrlTrunk = "https://mifos.dev.java.net/svn/mifos/trunk";
        assertEquals("trunk", mojo.filterBranchFromScmUrl(scmUrlTrunk));
        String scmUrlBranch = "https://mifos.dev.java.net/svn/mifos/branches/v1.2.x";
        assertEquals("branches/v1.2.x", mojo.filterBranchFromScmUrl(scmUrlBranch));
        String scmUrlTag = "https://mifos.dev.java.net/svn/mifos/tags/v1.2.1";
        assertEquals("tags/v1.2.1", mojo.filterBranchFromScmUrl(scmUrlTag));
    }

    @Test
    void filterBranchFromScmUrlWithSubFolder() {
        CreateMojo mojo = new CreateMojo();
        String scmUrlTrunk = "https://mifos.dev.java.net/svn/mifos/trunk/subfolder";
        assertEquals("trunk", mojo.filterBranchFromScmUrl(scmUrlTrunk));
        String scmUrlBranch = "https://mifos.dev.java.net/svn/mifos/branches/v1.2.x/subfolder";
        assertEquals("branches/v1.2.x", mojo.filterBranchFromScmUrl(scmUrlBranch));
        String scmUrlTag = "https://mifos.dev.java.net/svn/mifos/tags/v1.2.1/subfolder";
        assertEquals("tags/v1.2.1", mojo.filterBranchFromScmUrl(scmUrlTag));
    }

    @Test
    void filterNonStandardBranchFromScmUrl() {
        CreateMojo mojo = new CreateMojo();
        mojo.setScmBranchNamePattern(".*((dev-trunk)[^/]*).*");
        String scmUrlTrunk = "https://mifos.dev.java.net/svn/mifos/dev-trunk";
        assertEquals("dev-trunk", mojo.filterBranchFromScmUrl(scmUrlTrunk));
        mojo.setScmBranchNamePattern(".*((dev-branches)/[^/]*).*");
        String scmUrlBranch = "https://mifos.dev.java.net/svn/mifos/dev-branches/v1.2.x";
        assertEquals("dev-branches/v1.2.x", mojo.filterBranchFromScmUrl(scmUrlBranch));
        mojo.setScmBranchNamePattern(".*((dev-tags)/[^/]*).*");
        String scmUrlTag = "https://mifos.dev.java.net/svn/mifos/dev-tags/v1.2.1";
        assertEquals("dev-tags/v1.2.1", mojo.filterBranchFromScmUrl(scmUrlTag));
    }

    @Test
    void filterNonStandardBranchFromScmUrlWithSubFolder() {
        CreateMojo mojo = new CreateMojo();
        mojo.setScmBranchNamePattern(".*((dev-trunk)[^/]*).*");
        String scmUrlTrunk = "https://mifos.dev.java.net/svn/mifos/dev-trunk/subfolder";
        assertEquals("dev-trunk", mojo.filterBranchFromScmUrl(scmUrlTrunk));
        mojo.setScmBranchNamePattern(".*((dev-branches)/[^/]*).*");
        String scmUrlBranch = "https://mifos.dev.java.net/svn/mifos/dev-branches/v1.2.x/subfolder";
        assertEquals("dev-branches/v1.2.x", mojo.filterBranchFromScmUrl(scmUrlBranch));
        mojo.setScmBranchNamePattern(".*((dev-tags)/[^/]*).*");
        String scmUrlTag = "https://mifos.dev.java.net/svn/mifos/dev-tags/v1.2.1/subfolder";
        assertEquals("dev-tags/v1.2.1", mojo.filterBranchFromScmUrl(scmUrlTag));
    }

    @Test
    void scmBranchNamePatternWithAlternatives() {
        CreateMojo mojo = new CreateMojo();
        mojo.setScmBranchNamePattern("/(dev-trunk|dev-(?:branches|tags)/[^/]+)(?:/|$)");
        String root = "https://svn.example.org/project/";
        assertEquals("dev-trunk", mojo.filterBranchFromScmUrl(root + "dev-trunk"));
        assertEquals("dev-branches/1.2.x", mojo.filterBranchFromScmUrl(root + "dev-branches/1.2.x/module"));
        assertEquals("dev-tags/1.2.1", mojo.filterBranchFromScmUrl(root + "dev-tags/1.2.1"));
    }

    @Test
    void nonMatchingScmBranchNamePattern() {
        CreateMojo mojo = new CreateMojo();
        mojo.setScmBranchNamePattern("/(dev-trunk)");
        String root = "https://svn.example.org/project/";
        assertEquals("trunk", mojo.filterBranchFromScmUrl(root + "trunk-2.x/module"));
        assertEquals("branches/1.2.x", mojo.filterBranchFromScmUrl(root + "branches/1.2.x"));
        assertEquals("UNKNOWN", mojo.filterBranchFromScmUrl(root + "module"));
    }

    @Test
    void scmBranchNamePatternWithoutGroup() {
        CreateMojo mojo = new CreateMojo();
        mojo.setScmBranchNamePattern("dev-trunk");
        assertEquals("UNKNOWN", mojo.filterBranchFromScmUrl("https://svn.example.org/project/dev-trunk"));
    }

    @Test
    void nullScmUrl() {
        CreateMojo mojo = new CreateMojo();
        assertEquals("UNKNOWN", mojo.filterBranchFromScmUrl(null));
        mojo.setScmBranchNamePattern("/(dev-trunk)");
        assertEquals("UNKNOWN", mojo.filterBranchFromScmUrl(null));
    }

    @Test
    void specialItemScmVersion() throws Exception {
        CreateMojo mojo = new CreateMojo();
        mojo.setBuildNumberPropertiesFileLocation(new File(folder, "target/buildNumber.properties"));
        mojo.setFormat("{0}-{1}-{2}");
        mojo.setItems(asList("buildNumber0", "scmVersion", "buildNumber0"));
        File file = new File(folder, "target/buildNumber.properties");
        file.delete();
        mojo.setRevisionOnScmFailure("scmrevision");
        mojo.setScmManager(new ScmManagerMock());
        mojo.setUrlScm("http://nonexistent");

        mojo.execute();
        String rev = mojo.getRevision();

        assertEquals("1-scmrevision-2", rev);
    }

    @Test
    void test() throws Exception {
        CreateMojo mojo = new CreateMojo();
        mojo.setBuildNumberPropertiesFileLocation(new File(folder, "target/buildNumber.properties"));
        mojo.setFormat("{0}-{1}-{2}");
        mojo.setItems(asList("buildNumber0", "scmVersion", "buildNumber0"));
        mojo.setFailTheBuild(false);
        mojo.setScmManager(new ScmManagerMock());
        mojo.setUrlScm("http://nonexistent");

        mojo.execute();
        String rev = mojo.getRevision();

        assertEquals("1--2", rev);
    }

    private class ScmManagerMock implements ScmManager {

        @Override
        public ScmRepository makeScmRepository(String string)
                throws ScmRepositoryException, NoSuchScmProviderException {
            throw new ScmRepositoryException("No SCM for testing.");
        }

        @Override
        public ScmRepository makeProviderScmRepository(String string, File file)
                throws ScmRepositoryException, UnknownRepositoryStructure, NoSuchScmProviderException {
            throw new ScmRepositoryException("No SCM for testing.");
        }

        @Override
        public Optional<ScmRepository> makeProviderScmRepository(File file) {
            return Optional.empty();
        }

        @Override
        public List<String> validateScmRepository(String string) {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public ScmProvider getProviderByUrl(String string) throws ScmRepositoryException, NoSuchScmProviderException {
            throw new ScmRepositoryException("No SCM for testing.");
        }

        @Override
        public ScmProvider getProviderByType(String string) throws NoSuchScmProviderException {
            throw new NoSuchScmProviderException("No SCM for testing.");
        }

        @Override
        public ScmProvider getProviderByRepository(ScmRepository sr) throws NoSuchScmProviderException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public void setScmProvider(String string, ScmProvider sp) {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public void setScmProviderImplementation(String string, String string1) {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public AddScmResult add(ScmRepository sr, ScmFileSet sfs) throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public AddScmResult add(ScmRepository sr, ScmFileSet sfs, String string) throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public BranchScmResult branch(ScmRepository sr, ScmFileSet sfs, String string) throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public BranchScmResult branch(ScmRepository sr, ScmFileSet sfs, String string, String string1)
                throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public ChangeLogScmResult changeLog(
                ScmRepository sr, ScmFileSet sfs, Date date, Date date1, int i, ScmBranch sb) throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public ChangeLogScmResult changeLog(
                ScmRepository sr, ScmFileSet sfs, Date date, Date date1, int i, ScmBranch sb, String string)
                throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public ChangeLogScmResult changeLog(ChangeLogScmRequest changeLogScmRequest) throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public ChangeLogScmResult changeLog(ScmRepository sr, ScmFileSet sfs, ScmVersion sv, ScmVersion sv1)
                throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public ChangeLogScmResult changeLog(
                ScmRepository sr, ScmFileSet sfs, ScmVersion sv, ScmVersion sv1, String string) throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public CheckInScmResult checkIn(ScmRepository sr, ScmFileSet sfs, String string) throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public CheckInScmResult checkIn(ScmRepository sr, ScmFileSet sfs, ScmVersion sv, String string)
                throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public CheckInScmResult checkIn(ScmRepository sr, ScmFileSet sfs, CommandParameters commandParameters)
                throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public CheckOutScmResult checkOut(ScmRepository sr, ScmFileSet sfs) throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public CheckOutScmResult checkOut(ScmRepository sr, ScmFileSet sfs, ScmVersion sv) throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public CheckOutScmResult checkOut(ScmRepository sr, ScmFileSet sfs, boolean bln) throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public CheckOutScmResult checkOut(ScmRepository sr, ScmFileSet sfs, ScmVersion sv, boolean bln)
                throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public DiffScmResult diff(ScmRepository sr, ScmFileSet sfs, ScmVersion sv, ScmVersion sv1) throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public EditScmResult edit(ScmRepository sr, ScmFileSet sfs) throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public ExportScmResult export(ScmRepository sr, ScmFileSet sfs) throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public ExportScmResult export(ScmRepository sr, ScmFileSet sfs, ScmVersion sv) throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public ExportScmResult export(ScmRepository sr, ScmFileSet sfs, String string) throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public ExportScmResult export(ScmRepository sr, ScmFileSet sfs, ScmVersion sv, String string)
                throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public ListScmResult list(ScmRepository sr, ScmFileSet sfs, boolean bln, ScmVersion sv) throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public MkdirScmResult mkdir(ScmRepository sr, ScmFileSet sfs, String string, boolean bln) throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public RemoveScmResult remove(ScmRepository sr, ScmFileSet sfs, String string) throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public StatusScmResult status(ScmRepository sr, ScmFileSet sfs) throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public TagScmResult tag(ScmRepository sr, ScmFileSet sfs, String string) throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public TagScmResult tag(ScmRepository sr, ScmFileSet sfs, String string, String string1) throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public UnEditScmResult unedit(ScmRepository sr, ScmFileSet sfs) throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public UpdateScmResult update(ScmRepository sr, ScmFileSet sfs) throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public UpdateScmResult update(ScmRepository sr, ScmFileSet sfs, ScmVersion sv) throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public UpdateScmResult update(ScmRepository sr, ScmFileSet sfs, boolean bln) throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public UpdateScmResult update(ScmRepository sr, ScmFileSet sfs, ScmVersion sv, boolean bln)
                throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public UpdateScmResult update(ScmRepository sr, ScmFileSet sfs, String string) throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public UpdateScmResult update(ScmRepository sr, ScmFileSet sfs, ScmVersion sv, String string)
                throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public UpdateScmResult update(ScmRepository sr, ScmFileSet sfs, Date date) throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public UpdateScmResult update(ScmRepository sr, ScmFileSet sfs, ScmVersion sv, Date date) throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public UpdateScmResult update(ScmRepository sr, ScmFileSet sfs, Date date, String string) throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public UpdateScmResult update(ScmRepository sr, ScmFileSet sfs, ScmVersion sv, Date date, String string)
                throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public BlameScmResult blame(ScmRepository sr, ScmFileSet sfs, String string) throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public BlameScmResult blame(BlameScmRequest blameScmRequest) throws ScmException {
            throw new UnsupportedOperationException("Not supported yet.");
        }
    }
}
