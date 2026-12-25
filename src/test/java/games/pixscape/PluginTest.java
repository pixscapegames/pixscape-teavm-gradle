package games.pixscape;

import org.gradle.testkit.runner.GradleRunner;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.assertTrue;

public class PluginTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder();

    private static final String PIX = "id 'games.pixscape.teavm'\n";
    private static final String GDX = "id 'com.github.xpenatan.gdx-teavm' version '1.7.1'\n";
    private Path root() { return folder.getRoot().toPath(); }

    private GradleRunner game(String plugins, String body, String version) throws IOException {
        Files.writeString(root().resolve("settings.gradle"), """
            rootProject.name = 'test-game'
            dependencyResolutionManagement {
                repositories {
                    maven { url = uri('fixtures') }
                    mavenLocal()
                    mavenCentral()
                    maven {
                        url = uri('https://jitpack.io')
                        content {
                            includeModule('com.github.tommyettinger', 'textratypist')
                            includeModule('com.github.tommyettinger', 'regexodus')
                        }
                    }
                }
            }
            """);
        Files.writeString(root().resolve("build.gradle"), "plugins {\nid 'java'\n" + plugins + "}\n" + body);
        if (version != null) {
            Files.writeString(root().resolve("gradle.properties"), "pixscapeRuntimeVersion=" + version);
        }
        return GradleRunner.create().withPluginClasspath().withProjectDir(folder.getRoot())
            .withArguments("help", "--max-workers=2", "--stacktrace",
                "-Dmaven.repo.local=" + root().resolve("empty-maven"));
    }

    @Test public void noBackendIsInert() throws IOException {
        game(PIX, """
            assert !tasks.names.contains('discoverArtemis')
            assert !plugins.hasPlugin('com.github.xpenatan.gdx-teavm')
            assert configurations.runtimeClasspath.excludeRules.empty
            assert configurations.runtimeClasspath.allDependencies.empty
            """, null).build();
    }

    @Test public void bothOrdersAndRepeatedApplication() throws IOException {
        for (String order : new String[]{PIX + GDX, GDX + PIX}) {
            game(order, """
                apply plugin: 'games.pixscape.teavm'
                dependencies {
                    implementation "games.pixscape:pixscape-runtime-teavm:$pixscapeRuntimeVersion"
                }
                gdxTeaVM {
                    webDefaults { mainClass.set('demo.Game') }
                    js('release') { obfuscated.set(true) }
                    wasm('release') { obfuscated.set(true) }
                }
                afterEvaluate {
                    assert tasks.names.count { it == 'discoverArtemis' } == 1
                    def rules = configurations.runtimeClasspath.excludeRules*.module
                    assert rules.containsAll(['gdx-box2d','gwt-user'])
                    assert !configurations.runtimeClasspath.allDependencies.any { it.name == 'pixscape-teavm-gradle' }
                    ['generateJavaScript', 'gdx_teavm_web_js_release_compile', 'gdx_teavm_web_wasm_release_compile'].each { name ->
                        def compiler = tasks.getByName(name)
                        assert compiler.taskDependencies.getDependencies(compiler).contains(tasks.discoverArtemis)
                        if (System.getProperty('os.name').startsWith('Windows')) {
                            assert !compiler.getOutOfProcess().get()
                        }
                    }
                }
                """, "0.5.0").build();
        }
    }

    @Test public void versionMustBeExplicit() throws IOException {
        for (String v : new String[]{null, "latest.release", "0.5.0@zip", "0.5.0-SNAPSHOT"}) {
            assertTrue(game(GDX + PIX, "", v).buildAndFail().getOutput().contains("Set pixscapeRuntimeVersion"));
        }
    }

    @Test public void reportsMissingGameDependencies() throws IOException {
        String out = game(GDX + PIX, "configurations.runtimeClasspath.resolve()", "0.5.0")
            .buildAndFail().getOutput();
        assertTrue(out, out.contains("Expected Pixscape Web and Runtime 0.5.0"));
    }

    @Test public void refusesManualDiscovery() throws IOException {
        assertTrue(game(GDX + "id 'games.pixscape.teavm' apply false\n", """
            tasks.register('discoverArtemis')
            apply plugin: 'games.pixscape.teavm'
            """, "0.5.0").buildAndFail().getOutput().contains("discovery already configured"));
    }

    @Test public void invalidArchiveAndMissingConvention() throws IOException {
        for (String v : new String[]{"0.0.1", "0.0.2"}) {
            Path dir = Files.createDirectories(root().resolve("fixtures/games/pixscape/pixscape-runtime-teavm/" + v));
            String name = "pixscape-runtime-teavm-" + v;
            Files.writeString(dir.resolve(name + ".pom"), "<project><modelVersion>4.0.0</modelVersion>"
                + "<groupId>games.pixscape</groupId><artifactId>pixscape-runtime-teavm</artifactId>"
                + "<version>" + v + "</version></project>");
            Path jar = dir.resolve(name + ".jar");
            if (v.endsWith("1")) {
                Files.writeString(jar, "invalid archive");
            } else {
                try (var zip = new ZipOutputStream(Files.newOutputStream(jar))) {
                    zip.putNextEntry(new ZipEntry("other.txt"));
                    zip.write(1);
                }
            }
            String output = game(PIX + GDX, "", v).buildAndFail().getOutput();
            assertTrue(output, output.contains(v.endsWith("1") ? "Cannot read convention JAR" : "Expected exactly one non-empty"));
        }
    }
}
