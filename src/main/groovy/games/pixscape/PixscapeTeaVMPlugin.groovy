package games.pixscape

import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.component.ModuleComponentIdentifier

import java.util.zip.ZipFile

/**
 * Loads the discovery convention shipped by the game's Pixscape Web module.
 * Apply before configuring gdxTeaVM targets, with either plugin order.
 * Projects without gdx-teavm retain their original tasks and dependencies.
 */
class PixscapeTeaVMPlugin implements Plugin<Project> {
    private static final String GROUP = 'games.pixscape'
    private static final String WEB = 'pixscape-runtime-teavm'
    private static final String SCRIPT = 'gradle/pixscape-teavm.gradle'

    /** Waits for the backend to expose webDefaults, without applying it. */
    @Override
    void apply(Project project) {
        project.pluginManager.withPlugin('com.github.xpenatan.gdx-teavm') {
            configureWeb(project)
        }
    }

    private static void configureWeb(Project project) {
        if (project.tasks.names.contains('discoverArtemis')) {
            throw new GradleException("Pixscape discovery already configured in ${project.path}. Remove the manual convention.")
        }
        def version = project.providers.gradleProperty('pixscapeRuntimeVersion').orNull
        if (!(version ==~ /[0-9]+\.[0-9]+\.[0-9]+/)) {
            throw new GradleException('Set pixscapeRuntimeVersion in gradle.properties to an exact Runtime release (e.g. 0.5.0).')
        }
        def jar = conventionJar(project, version)
        if (System.getProperty('os.name').startsWith('Windows')) {
            project.extensions.getByName('gdxTeaVM').getWebDefaults().getOutOfProcess().set(false)
        }
        project.configurations.configureEach { configuration ->
            configuration.exclude(group: 'com.badlogicgames.gdx', module: 'gdx-box2d')
            configuration.exclude(group: 'org.gwtproject', module: 'gwt-user')
        }
        project.configurations.named('runtimeClasspath').configure { runtime ->
            runtime.incoming.afterResolve { incoming ->
                def modules = incoming.resolutionResult.allComponents*.id.findAll {
                    it instanceof ModuleComponentIdentifier && it.group == GROUP && it.module in [WEB, 'pixscape-runtime']
                }
                if (modules*.module.toSet() != [WEB, 'pixscape-runtime'].toSet() || modules.any { it.version != version }) {
                    throw new GradleException("Expected Pixscape Web and Runtime ${version} on runtimeClasspath. Found ${modules}. Check pixscapeRuntimeVersion.")
                }
            }
        }
        project.logger.info("Pixscape convention ${project.path} from ${jar}")
        project.apply(from: project.resources.text.fromArchiveEntry(jar, SCRIPT))
    }

    private static File conventionJar(Project project, String version) {
        def coordinate = "$GROUP:$WEB:$version"
        def rules = project.configurations.detachedConfiguration(project.dependencies.create(coordinate))
        rules.transitive = false
        def artifacts = rules.incoming.artifacts.artifacts
        if (artifacts.size() != 1) {
            throw new GradleException("Expected one convention JAR for $coordinate, found ${artifacts.size()}")
        }
        def artifact = artifacts.first()
        def id = artifact.id.componentIdentifier
        def jar = artifact.file
        if (!(id instanceof ModuleComponentIdentifier) || id.group != GROUP || id.module != WEB ||
            id.version != version || jar.name != "$WEB-${version}.jar") {
            throw new GradleException("Expected $coordinate, resolved $id ($jar)")
        }
        try {
            new ZipFile(jar).withCloseable { zip ->
                def matches = zip.entries().findAll { it.name == SCRIPT }
                if (matches.size() != 1 || matches.first().size <= 0) {
                    throw new GradleException("Expected exactly one non-empty $SCRIPT in $coordinate, found ${matches.size()}")
                }
            }
        } catch (IOException ex) {
            throw new GradleException("Cannot read convention JAR for $coordinate", ex)
        }
        return jar
    }
}
