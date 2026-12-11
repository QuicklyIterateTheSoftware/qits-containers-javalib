package eu.wohlben.qits.containers.driver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.wohlben.qits.containers.driver.spec.LabelNamespace;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The listings, made for real against a stand-in binary (qits-3713).
 *
 * <p>They were read with the short bound, which keeps the TAIL and never said it had cut anything:
 * on a host with 1,225 dangling volumes {@code listDanglingVolumes} answered about 123 of them. What
 * is pinned here is that a long listing is read whole and that one too long even for its bound is
 * a failed listing — empty, per the class javadoc — rather than the part that fit.
 */
class DockerListingCallTest {

  private static final Duration TIMEOUT = Duration.ofSeconds(30);

  /** A docker that prints {@code count} 64-character volume names, one per line. */
  private static String printing(int count) {
    return """
        #!/bin/bash
        for i in $(seq 1 %d); do printf 'v%%063d\\n' "$i"; done
        exit 0
        """
        .formatted(count);
  }

  private static DockerContainersDriver driverRunning(Path script, String body) throws IOException {
    Files.writeString(script, body);
    script.toFile().setExecutable(true);
    return new DockerContainersDriver(
        script.toString(), new LabelNamespace("qits.containers."), () -> "");
  }

  /** The stand-in itself, as a whole argv — the bounded calls below take the command as given. */
  private static List<String> argv(Path dir) {
    return List.of(dir.resolve("docker").toString());
  }

  @Test
  void aListingFarLongerThanTheShortBoundIsReadInFull(@TempDir Path dir) throws IOException {
    // The live host's count: 1,225 names of 64 characters is ~80,000 characters, ten times the
    // short bound that used to cut it to its last ~123 lines.
    DockerContainersDriver driver = driverRunning(dir.resolve("docker"), printing(1_225));

    List<String> dangling = driver.listDanglingVolumes(TIMEOUT);

    assertEquals(1_225, dangling.size());
    assertEquals("v" + "0".repeat(62) + "1", dangling.get(0), "the front is the part a cut drops");
    assertEquals("v" + "0".repeat(59) + "1225", dangling.get(1_224));
  }

  @Test
  void everyListingIsReadWithTheListingBound(@TempDir Path dir) throws IOException {
    DockerContainersDriver driver = driverRunning(dir.resolve("docker"), printing(1_225));

    assertEquals(1_225, driver.listByLabels(Map.of("k", "v"), TIMEOUT).size());
    assertEquals(1_225, driver.listVolumesByLabels(Map.of("k", "v"), TIMEOUT).size());
    assertEquals(1_225, driver.listBuildxBuilders(TIMEOUT).size());
  }

  @Test
  void aListingTooLongForItsBoundIsAFailedListingNotThePartThatFit(@TempDir Path dir)
      throws IOException {
    // 200 lines of 65 characters against a bound of 8,000: the tail that would fit is ~123 lines,
    // exactly the shape of the live defect. It must answer nothing rather than those.
    DockerContainersDriver driver = driverRunning(dir.resolve("docker"), printing(200));

    List<String> cut = driver.lines("the volume listing", argv(dir), TIMEOUT, 8_000);

    assertTrue(cut.isEmpty(), "a cut listing is refused, got " + cut.size() + " entries");
    assertEquals(
        200,
        driver.lines("the volume listing", argv(dir), TIMEOUT, 64_000).size(),
        "the same listing under a bound it fits is read whole, so the refusal above is the cut");
  }

  @Test
  void aListingThatFitsItsBoundIsUnchanged(@TempDir Path dir) throws IOException {
    DockerContainersDriver driver =
        driverRunning(
            dir.resolve("docker"),
            """
            #!/bin/bash
            printf '  abc  \\n\\ndef\\n'
            exit 0
            """);

    assertEquals(List.of("abc", "def"), driver.lines("the listing", argv(dir), TIMEOUT, 8_000));
    assertEquals(List.of("abc", "def"), driver.listDanglingVolumes(TIMEOUT));
  }

  @Test
  void aRefusedListingStillDegradesToEmpty(@TempDir Path dir) throws IOException {
    DockerContainersDriver driver =
        driverRunning(
            dir.resolve("docker"),
            """
            #!/bin/bash
            echo 'Cannot connect to the Docker daemon' >&2
            exit 1
            """);

    assertTrue(driver.listDanglingVolumes(TIMEOUT).isEmpty());
  }

  @Test
  void theVolumeSizesAreReadInFullFarPastTheShortBound(@TempDir Path dir) throws IOException {
    // qits-3677: 1,225 volume lines (~90,000 characters) from `system df -v`, and only when the
    // argv asked for the verbose answer.
    DockerContainersDriver driver =
        driverRunning(
            dir.resolve("docker"),
            """
            #!/bin/bash
            [ "$1 $2 $3" = "system df -v" ] || { echo "unexpected argv: $*" >&2; exit 2; }
            for i in $(seq 1 1225); do printf 'v%063d|1|1.5GB\\n' "$i"; done
            exit 0
            """);

    List<ContainersDriver.VolumeUsage> sizes = driver.volumeUsage(TIMEOUT);

    assertEquals(1_225, sizes.size());
    assertEquals(
        new ContainersDriver.VolumeUsage("v" + "0".repeat(62) + "1", 1_500_000_000L, 1),
        sizes.get(0));
  }

  @Test
  void volumeSizesDockerDidNotGiveAreAFailureNotAnEmptyHost(@TempDir Path dir) throws IOException {
    DockerContainersDriver driver =
        driverRunning(
            dir.resolve("docker"),
            """
            #!/bin/bash
            echo 'Cannot connect to the Docker daemon' >&2
            exit 1
            """);

    assertThrows(IllegalStateException.class, () -> driver.volumeUsage(TIMEOUT));
  }
}
