# Agent guide for buildnumber-maven-plugin

## Layout

- One module with the goals `create` (`CreateMojo`), `create-metadata` (`CreateMetadataMojo`),
  `create-timestamp` (`CreateTimestampMojo`) and `hgchangeset` (`HgChangeSetMojo`), in
  `org.codehaus.mojo.build`. `AbstractScmMojo` holds the SCM handling they share; the metadata
  file formats are `PropertiesOutputFormat` and `JsonOutputFormat`.
- The site is built from `src/site/markdown` pages.

## Build gates

- Main code must use the Java 8 API: mojo-parent sets `maven.compiler.release` to 8.
- On JDK 17+, `process-sources` formats Java (palantir-java-format) and Markdown locally and checks them when `CI` is set. Run `mvn spotless:apply` after Markdown edits.
- The plugin compiles against the latest Maven 3.9.x (`mavenVersion`) and declares a literal
  `<prerequisites><maven>3.9.0</maven>`; keep the two apart, so raising `mavenVersion` does not
  raise the prerequisite. Building the plugin itself needs Maven 3.9 (`minimalMavenBuildVersion`).
- `.github/workflows/maven.yml` calls the MojoHaus `maven-verify.yml` workflow in `mojohaus/.github`.
  Branches in this repository build under the push event.

## Tests

For revision lookup changes, name the SCM provider and check the property the build receives with
and without revision data.

- JUnit 5 only. The unit tests are `TestCreateMojo` and the output format tests in
  `src/test/java/org/codehaus/mojo/build`.
- The integration tests are maven-invoker-plugin projects in `src/it`, one directory per fixture with
  an `invoker.properties` (goals), a `verify.groovy` (plain Groovy asserts on `build.log` and the
  built jar or files) and, where needed, a `prebuild.groovy` or `selector.groovy`. Fixture POMs
  take the plugin version as `@project.version@`. `src/it/settings.xml` points at the local
  repository.
- The `run-its` profile activates when `src/it` exists. It installs the plugin into
  `target/local-repo` and runs the fixtures with the Maven that runs the build, so the Maven 4
  CI job tests the plugin on Maven 4. Skip the ITs or run one:

  ```shell
  mvn -B -P '!run-its' test
  mvn -B verify -Dinvoker.test=create-metadata-it
  ```
- The SCM fixtures carry their repository metadata as `dotGitDir` and `dotSvnDir` directories, which
  `prebuild.groovy` copies to `.git` and `.svn` in the cloned project under `target/it`, so the
  fixtures are not nested repositories. `failed-local-change` instead creates its repository in
  `prebuild.groovy`, because the plugin's own filtering changes `pom.xml` and the committed copy would
  differ from it.
- `basic-it` needs a `svn` client 1.8 or later and has a `selector.groovy` that skips it without one.
  The shared CI build installs no Subversion client, so it runs only on a machine that has one;
  `basic-it-svnjava` reads the working copy with SVNKit and runs everywhere.
- Add an integration test only for what needs a real Maven build, such as the lifecycle binding or
  the manifest entries; prefer a unit test otherwise.

## Dependencies

- Deliberate pins in `.github/dependabot.yml`: Maven artifacts stay below 3.10.0, the Maven 3.9.x
  line being the plugin baseline, and plexus-xml below 4.0.0 because 4.x depends on the Maven 4
  XML API.

## Documentation updates

Update affected docs in the same PR for user or contributor changes. Internal refactors need no docs.

- A new goal, parameter or default: the mojo Javadoc, which becomes the goal page, and the goal
  list in `src/site/markdown/index.md`.
- New or changed usage: an example in `src/site/markdown/usage.md`; a recurring question goes in
  `src/site/markdown/faq.md`. The site pages are plain Markdown, so write the plugin version in
  examples as `<version><!-- latest release --></version>`, never as a number.
- Update the menu in `src/site/site.xml` when pages change. Preserve published URLs.
- Keep requirements, build and release steps in `README.md`.
- Record new conventions, gates and fixtures here.

Check the result with `mvn site` and open `target/site/index.html`.

## Pull requests

- Squash or rebase only. Release Drafter uses PR titles and labels, so describe the change for users.

