Usage
=====

This plugin works in one of 3 ways: with an SCM, with a sequential build number, or with a timestamp.

No matter which method you choose, you must include it in your pom:

```xml
<build>
  <plugins>
    <plugin>
      <groupId>org.codehaus.mojo</groupId>
      <artifactId>buildnumber-maven-plugin</artifactId>
      <version><!-- latest release --></version>
      <executions>
        <execution>
          <phase>validate</phase>
          <goals>
            <goal>create</goal>
          </goals>
        </execution>
      </executions>
      <configuration>
        <doCheck>true</doCheck>
        <doUpdate>true</doUpdate>
      </configuration>
    </plugin>
  </plugins>
</build>
```

This will cause the create goal of the buildNumber plugin to be executed during the validate phase. It will first
check to see if you have locally modified files, and will fail if there are any. You can suppress this
behaviour with `-Dmaven.buildNumber.doCheck=false` (or remove/change the configuration info).

The buildNumber plugin will then update your local repository. This is done because local revision might not be the same
locally as the last one on some remote server (example for svn: 'svn info' grabs the revision out of your
local repository, and is not necessarily the same as the revision in the remote repository). You should
probably deal with these changes before creating a build in any case. Again, this behaviour can be suppressed
with `-Dmaven.buildNumber.doUpdate=false`.

You then need to do something with the revision provided by the plugin. The revision number is available using
`${buildNumber}` in your pom. For example:

```xml
<build>
  <finalName>${project.artifactId}-${project.version}-r${buildNumber}</finalName>
</build>
```

or to place in the manifest (META-INF/MANIFEST.mf) of your jar:

```xml
<build>
  ...
  <plugins>
    <plugin>
      <groupId>org.apache.maven.plugins</groupId>
      <artifactId>maven-jar-plugin</artifactId>
      <version>3.0.2</version>
      <configuration>
        <archive>
          <manifest>
            <addDefaultImplementationEntries>true</addDefaultImplementationEntries>
          </manifest>
          <manifestEntries>
            <Implementation-Build>${buildNumber}</Implementation-Build>
          </manifestEntries>
        </archive>
      </configuration>
    </plugin>
  </plugins>
</build>
```

or war:

```xml
<build>
  ...
  <plugins>
    <plugin>
      <groupId>org.apache.maven.plugins</groupId>
      <artifactId>maven-war-plugin</artifactId>
      <version>3.0.0</version>
      <configuration>
        <archive>
          <manifest>
            <addDefaultImplementationEntries>true</addDefaultImplementationEntries>
          </manifest>
          <manifestEntries>
            <Implementation-Build>${buildNumber}</Implementation-Build>
          </manifestEntries>
        </archive>
      </configuration>
    </plugin>
  </plugins>
</build>
```

The `${scmBranch}` property is also populated to provide
the SCM branch.

**Note:** Older version of the jar and war plugin don't require the
manifest/addDefaultImplementationEntries element, and in fact will fail
if present. The new versions require this element.

You can also configure the plugin to be more flexible.

```xml
<build>
  <plugins>
    <plugin>
      <groupId>org.codehaus.mojo</groupId>
      <artifactId>buildnumber-maven-plugin</artifactId>
      <configuration>
        <format>At {1,time} on {1,date}, there was {2} on planet {0,number,integer}.</format>
        <items>
          <item implementation="java.lang.Integer">7</item>
          <item>timestamp</item>
          <item>a disturbance in the Force</item>
        </items>
      </configuration>
      <executions>
        <execution>
          <phase>validate</phase>
          <goals>
            <goal>create</goal>
          </goals>
        </execution>
      </executions>
    </plugin>
  </plugins>
</build>
```

Other more useful configurations might be:

```xml
<configuration>
  <format>{0,number}.{1,number}.{2,number}</format>
  <items>
    <item>buildNumber0</item>
    <item>buildNumber1</item>
    <item>buildNumber2</item>
  </items>
</configuration>
```

or, to combine the SCM branch with the revision (`scmBranch` is an item since 3.4.0):

```xml
<configuration>
  <format>{0}-{1}</format>
  <items>
    <item>scmBranch</item>
    <item>scmVersion</item>
  </items>
</configuration>
```

or:

```xml
<configuration>
  <format>yyyy-MM-dd HH:mm:ss</format>
  <items>
    <item>timestamp</item>
  </items>
</configuration>
```

The plugin simply uses the
[MessageFormat class](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/text/MessageFormat.html)
to produce `${buildNumber}`, and thus the above configurations would produce:

```text
At 12:30 PM on Jul 3, 2053, there was a disturbance in the Force on planet 7.
```

and

```text
2.0.3
```

and

```text
2005-10-06 2:22:55
```

respectively.

When you specify the special items of `"buildNumber\d*"` or `"timestamp"`, then some magic is performed. For each unique
buildNumber, a properties file (see [buildNumberPropertiesFileLocation](./create-mojo.html#buildNumberPropertiesFileLocation)) will be created (or read if it exists) which holds an integer, starting
at 1. That number will be incremented on each access. Of course, the given example is somewhat non-sensical, since it
will increment all 3 numbers on each build, but it shows the type of flexibility available. For each timestamp, you
simply get the current date and time.

Here is some additional writeup on [how to version your projects with this plugin](http://apollo.ucalgary.ca/tlcprojectswiki/index.php/Public/Project_Versioning_-_Best_Practices#Build_Versioning). It even details how to access the version number in your code.

Branch name in a non-standard Subversion layout
-----------------------------------------------

For Subversion, `${scmBranch}` comes from the URL of the working copy, and the plugin knows the `trunk`, `branches` and
`tags` directories. For other names, set `scmBranchNamePattern` (since 3.4.2) to a regular expression whose first
capturing group is the branch name:

```xml
<configuration>
  <scmBranchNamePattern>/(dev-trunk|dev-(?:branches|tags)/[^/]+)(?:/|$)</scmBranchNamePattern>
</configuration>
```

For the URL `https://svn.example.org/project/dev-branches/1.2.x/module`, `${scmBranch}` is `dev-branches/1.2.x`. If the
expression is not found in the URL, the branch name is resolved as without the parameter.

Revision timestamp
------------------

The `timestamp` property holds the time of the build. To store the date of the last change in the SCM as well, set
`getRevisionTimestamp` (since 3.4.2):

```xml
<configuration>
  <getRevisionTimestamp>true</getRevisionTimestamp>
</configuration>
```

The date is stored in `${revisionTimestamp}` in ISO 8601 format, for example `2026-07-29T18:40:00-03:00`. Use
`revisionTimestampPropertyName` to choose another property name, and `revisionTimestampFormat` to set a
[DateTimeFormatter](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/time/format/DateTimeFormatter.html)
pattern. With a pattern, the date is converted to UTC.

```xml
<configuration>
  <getRevisionTimestamp>true</getRevisionTimestamp>
  <revisionTimestampFormat>yyyyMMdd-HHmm</revisionTimestampFormat>
</configuration>
```

For Git, the date is the author date of the last commit that is not a merge. For Subversion, it is the last changed
date that `svn info` reports, with the UTC offset of the build machine unless you set a pattern. Mercurial and the
svnjava provider give no date, so the plugin logs a warning and does not set the property.

Git short revision ID
---------------------

From the version 1.1 you can specify the length for the Git revision.
To enable this feature you have to specify the new tag `<shortRevisionLength>` in the `<configuration>` section.
For exemple:

```xml
<configuration>
   <shortRevisionLength>5</shortRevisionLength>
</configuration>
```

the output of the found git revision will have only 5 characters:

```text
instead of b0c1c69be579175e63eeb1c056d607f01ab61e96 you will have only b0c1c
```

**Note:** this feature uses internally the **git rev-parse --short** command and the revision length is set to minimum 4 characters.
So you can't have the revision id shorter then 4 characters. Even if you specify the length between 0 and 4, the plugin will inform you about this situation and the minimum value (4) will be used.

Using svnjava provider
----------------------

If you need to execute the plugin on machine without any svn in the path you can configure
the mojo to use the svnjava provider.

The plugin bundles the `svnexe` provider only. The svnjava provider,
[maven-scm-provider-svnjava](https://github.com/olamy/maven-scm-provider-svnjava), relies on svnkit and is not
bundled since 3.4.0, so add it, and the svnkit version it should use, to the dependencies of the plugin.

```xml
<build>
  <plugins>
    <plugin>
      <groupId>org.codehaus.mojo</groupId>
      <artifactId>buildnumber-maven-plugin</artifactId>
      <dependencies>
        <dependency>
          <groupId>com.google.code.maven-scm-provider-svnjava</groupId>
          <artifactId>maven-scm-provider-svnjava</artifactId>
          <version>2.3.0</version>
          <exclusions>
            <exclusion>
              <groupId>org.tmatesoft.svnkit</groupId>
              <artifactId>svnkit</artifactId>
            </exclusion>
          </exclusions>
        </dependency>
        <dependency>
          <groupId>org.tmatesoft.svnkit</groupId>
          <artifactId>svnkit</artifactId>
          <version>1.10.11</version>
        </dependency>
      </dependencies>
      <executions>
        <execution>
          <phase>validate</phase>
          <goals>
            <goal>create</goal>
          </goals>
        </execution>
      </executions>
      <configuration>
        <doCheck>true</doCheck>
        <doUpdate>true</doUpdate>
        <providerImplementations>
          <svn>javasvn</svn>
        </providerImplementations>
      </configuration>
    </plugin>
  </plugins>
</build>
```

Using Perforce P4Maven provider
-------------------------------

To use this plugin with [Perforce P4Maven Provider](https://swarm.workshop.perforce.com/files/guest/dantran/p4maven),
add p4maven-provider to dependencies list.

```xml
<build>
  <plugins>
    <plugin>
      <groupId>org.codehaus.mojo</groupId>
      <artifactId>buildnumber-maven-plugin</artifactId>
      <dependencies>
        <dependency>
          <groupId>com.perforce.p4maven</groupId>
          <artifactId>p4maven-provider</artifactId>
          <version>${p4maven.version}</version>
        </dependency>
      </dependencies>
      [...]
    </plugin>
  </plugins>
</build>
```

Create Build Metadata
---------------------

For quick discovery of a SCM revision of an snapshot/release artifact available at maven repository, use
buildnumber:create-metadata to deploy a build metadata file associate with a specific artifact of the same project.

```xml
<build>
  <plugins>
    <plugin>
      <groupId>org.codehaus.mojo</groupId>
      <artifactId>buildnumber-maven-plugin</artifactId>
      <executions>
        <execution>
          <phase>generate-resources</phase>
          <goals>
            <goal>create-metadata</goal>
          </goals>
        </execution>
      </executions>
      <configuration>
        <attach>true</attach>
        <!--make it available for jar/war classpath resource -->
        <addOutputDirectoryToResources>true</addOutputDirectoryToResources>
      </configuration>
    </plugin>
  </plugins>
</build>
```

The file is a Java properties file named `build.properties` in `target/generated/build-metadata`. Set
`outputName` or `outputDirectory` to change that. With `autoDetectOutputFormat` set to `true`, an
`outputName` that ends in `.json` produces JSON instead.
