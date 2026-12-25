# Local validation and manual release

Use JDK 21 and the checked-in wrapper. Work in a dedicated PowerShell session. These tasks only prepare files. They have no upload endpoint.

## Unsigned development repository

~~~powershell
$lab = Join-Path $env:TEMP ("pixscape-check-" + [guid]::NewGuid().ToString("N"))
$env:GRADLE_USER_HOME = "$lab\gradle"
$env:GRADLE_OPTS = "-Dmaven.repo.local=`"$lab\empty`""
.\gradlew.bat build validatePlugins
.\gradlew.bat publishAllPublicationsToDevelopmentRepository "-PdevelopmentDir=$lab\dev"
~~~

The [automatic Gradle publications](https://docs.gradle.org/current/userguide/java_gradle_plugin.html) are `pluginMaven` and `pixscapeTeaVMPluginMarkerMaven`. The implementation is `games.pixscape:pixscape-teavm-gradle:0.1.0`. The POM-only marker is `games.pixscape.teavm:games.pixscape.teavm.gradle.plugin:0.1.0` and depends only on that implementation.

For a local game, put `maven { url = uri(providers.gradleProperty('pluginRepo').get()) }` first in `pluginManagement.repositories` in `settings.gradle`. Pass `"-PpluginRepo=$lab\dev"` to the game wrapper. For a rehearsal use the extracted repository below instead. Keep public Runtime dependencies at the game's own version.

## Rehearsal

Use a fresh private GPG home and a disposable signing key whose user ID includes `TEST-ONLY`. Set `GNUPGHOME` to that absolute directory and `$fingerprint` to the full 40-character fingerprint of the signing key. Never reuse a personal key here. The bundle directory must have no existing destination for this version and mode.

~~~powershell
$flags = @('-PbundleMode=rehearsal', "-PbundleDir=$lab\bundles", "-PsigningFingerprint=$fingerprint")
.\gradlew.bat centralBundleZip @flags
if ($LASTEXITCODE -ne 0) { throw 'Bundle creation failed' }
.\gradlew.bat verifyCentralBundle @flags
if ($LASTEXITCODE -ne 0) { throw 'Bundle verification failed' }
Expand-Archive "$lab\bundles\TEST-ONLY-0.1.0\pixscape-teavm-gradle-0.1.0-TEST-ONLY.zip" "$lab\extracted"
~~~

Use a clean game to resolve both the marker and the implementation from the extracted files. Check runtime and build classpaths separately. Never upload a rehearsal archive.

## Release gate for the maintainer

1. Confirm ownership and publishing access for both `games.pixscape` and `games.pixscape.teavm` in the [Central Portal namespaces](https://central.sonatype.org/register/namespace/). Verify the release number is unused.
2. Confirm the [public repository](https://github.com/pixscapegames/pixscape-teavm-gradle), reviewed source tag, Apache 2.0 authorization, developer identity, SCM links and both POMs. Rebuild and test from a clean checkout of that tag. Review Windows, Linux and macOS results.
3. Set `GNUPGHOME` explicitly to the maintainer's signing environment and use the exact signing fingerprint. Confirm the corresponding public key is available to Central. The tasks invoke the GPG executable for detached ASCII signatures. Keep secret material and passphrases outside the project.
4. Only after these checks, run the following in a fresh release location.

~~~powershell
$lab = Join-Path $env:TEMP ("pixscape-release-" + [guid]::NewGuid().ToString("N"))
$flags = @('-PbundleMode=release', "-PbundleDir=$lab\bundles", "-PsigningFingerprint=$fingerprint", '-PconfirmRelease=pixscape-teavm-gradle-0.1.0')
.\gradlew.bat centralBundleZip @flags
if ($LASTEXITCODE -ne 0) { throw 'Release preparation failed' }
.\gradlew.bat verifyCentralBundle @flags
if ($LASTEXITCODE -ne 0) { throw 'Release verification failed' }
~~~

Review `release-0.1.0/pixscape-teavm-gradle-0.1.0-central.zip`. The exact list contains the main JAR, sources, Groovydoc, Gradle module, implementation POM and marker POM. Each has a detached signature and MD5, SHA-1, SHA-256 and SHA-512 digests. The ZIP contains 36 files. Check [Central requirements](https://central.sonatype.org/publish/requirements/) before [manual upload](https://central.sonatype.org/publish/publish-portal-upload/). Review validation results before choosing to publish. A local pass cannot establish Central acceptance.

## After publication

In a new game and an empty Gradle cache remove all file repositories, `mavenLocal()` entries and plugin classpath overrides. Use `mavenCentral()` in `pluginManagement.repositories` for this marker and in the dependency repositories. Retain the repositories needed by the backend and game libraries. Check both POMs and hashes against the release, then exercise the plugins DSL and LiftOff's direct implementation coordinate with `--refresh-dependencies --info`. Repeat LWJGL3, JS dev, JS release and WasmGC release from fresh outputs before proposing a LiftOff change.
