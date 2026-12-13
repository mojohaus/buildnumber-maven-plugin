def log = new File(basedir, "build.log").text
assert !log.contains("[ERROR]") : "build.log contains errors"

for (path in [
            "target/file1.json",
            "target/xxx/file1.json",
            "target/generated/build-metadata/build.properties",
            "target/classes/build.properties"
        ]) {
    assert new File(basedir, path).exists() : path + " is missing"
}

// With autoDetectOutputFormat, the .json extension selects JSON; the default would write properties.
for (path in ["target/file1.json", "target/xxx/file1.json"]) {
    def json = new groovy.json.JsonSlurper().parse(new File(basedir, path))
    assert json instanceof Map : path + " is not a JSON object"
    assert json.get('version') == '1.0-SNAPSHOT'
    assert json.get('revision') == 'UNKNOWN'
}
